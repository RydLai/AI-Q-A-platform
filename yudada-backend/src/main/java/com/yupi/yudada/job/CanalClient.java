package com.yupi.yudada.job;
import com.alibaba.otter.canal.client.*;
import com.alibaba.otter.canal.protocol.*;
import com.yupi.yudada.model.entity.Question;
import com.yupi.yudada.model.dto.es.QuestionEsDTO;
import com.yupi.yudada.service.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.data.elasticsearch.core.ElasticsearchRestTemplate;
import org.springframework.stereotype.Component;
import javax.annotation.*;
import java.net.InetSocketAddress;
import java.text.SimpleDateFormat;
import java.util.*;
@Component @Slf4j
public class CanalClient implements CommandLineRunner {
    @Resource private ElasticsearchRestTemplate esTemplate;
    @Resource private ResourceLockService locks;
    @Resource private SearchTaskQueue searchTasks;
    @Value("${canal.host:127.0.0.1}") private String host;
    @Value("${canal.port:11111}") private int port;
    @Value("${canal.destination:example}") private String destination;
    @Value("${canal.username:}") private String username;
    @Value("${canal.password:}") private String password;
    @Value("${canal.enabled:true}") private boolean enabled;
    private volatile boolean running=true, connected=false;
    private volatile long lastSuccess=0, failures=0;
    private Thread worker;
    @Override public void run(String... args) {
        if(!enabled) return;
        worker=new Thread(this::listen,"canal-question-sync"); worker.setDaemon(true); worker.start();
    }
    private void listen() {
        long backoff=1000;
        while(running && !Thread.currentThread().isInterrupted()) {
            CanalConnector connector=newConnector();
            try {
                connector.connect(); connector.subscribe("yudada\\.(question|app)"); connector.rollback(); connected=true;
                while(running) {
                    Message batch=connector.getWithoutAck(200);
                    if(batch.getId()<0 || batch.getEntries().isEmpty()) {pause(1000);continue;}
                    locks.withLock("question-index", () -> {processEntry(batch.getEntries()); return true;});
                    connector.ack(batch.getId()); lastSuccess=System.currentTimeMillis(); backoff=1000;
                }
            } catch(InterruptedException e) {Thread.currentThread().interrupt();break;}
            catch(Exception e) {failures++;log.warn("Canal 同步失败，将重连，累计失败次数 {}",failures,e);}
            finally {connected=false;try {connector.disconnect();} catch(Exception e) {log.debug("Canal 断开失败",e);}}
            if(running) try {pause(backoff);backoff=Math.min(30000,backoff*2);} catch(InterruptedException e) {Thread.currentThread().interrupt();break;}
        }
    }
    protected CanalConnector newConnector() {
        return CanalConnectors.newSingleConnector(new InetSocketAddress(host,port),destination,username,password);
    }
    protected void pause(long millis) throws InterruptedException {Thread.sleep(millis);}
    public void processEntry(List<CanalEntry.Entry> entries) throws Exception {
        for(CanalEntry.Entry entry:entries) {
            if(entry.getEntryType()!=CanalEntry.EntryType.ROWDATA || !"yudada".equals(entry.getHeader().getSchemaName())) continue;
            String table=entry.getHeader().getTableName();
            if(!"question".equals(table) && !"app".equals(table))continue;
            CanalEntry.RowChange change=CanalEntry.RowChange.parseFrom(entry.getStoreValue());
            if(change.getIsDdl()) continue;
            for(CanalEntry.RowData row:change.getRowDatasList()) {
                if("app".equals(table)) {
                    touchColumn(row.getBeforeColumnsList(),"id");touchColumn(row.getAfterColumnsList(),"id");continue;
                }
                touchColumn(row.getBeforeColumnsList(),"appId");touchColumn(row.getAfterColumnsList(),"appId");
                if(change.getEventType()==CanalEntry.EventType.DELETE) {
                    for(CanalEntry.Column c:row.getBeforeColumnsList()) if("id".equals(c.getName())) esTemplate.delete(c.getValue(),QuestionEsDTO.class);
                } else if(change.getEventType()==CanalEntry.EventType.INSERT || change.getEventType()==CanalEntry.EventType.UPDATE) {
                    Question q=fromColumns(row.getAfterColumnsList());
                    if(Integer.valueOf(1).equals(q.getIsDelete())) esTemplate.delete(String.valueOf(q.getId()),QuestionEsDTO.class);
                    else esTemplate.save(QuestionIndexService.convert(q));
                }
            }
        }
    }
    private void touchColumn(List<CanalEntry.Column> columns,String field) {
        for(CanalEntry.Column c:columns)if(field.equals(c.getName()) && !c.getIsNull())searchTasks.touch(Long.valueOf(c.getValue()));
    }
    public static Question fromColumns(List<CanalEntry.Column> columns) throws Exception {
        Question q=new Question();
        for(CanalEntry.Column c:columns) {
            if(c.getIsNull()) continue; String v=c.getValue();
            switch(c.getName()) {
                case "id":q.setId(Long.valueOf(v));break;
                case "appId":q.setAppId(Long.valueOf(v));break;
                case "userId":q.setUserId(Long.valueOf(v));break;
                case "isDelete":q.setIsDelete(Integer.valueOf(v));break;
                case "questionContent":q.setQuestionContent(v);break;
                case "updateTime":q.setUpdateTime(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(v));break;
                default:break;
            }
        }
        if(q.getId()==null) throw new IllegalArgumentException("Binlog 缺少题目编号");
        return q;
    }
    public Map<String,Object> status() {
        Map<String,Object> result=new LinkedHashMap<>(); result.put("enabled",enabled);result.put("connected",connected);
        result.put("lastSuccessfulBatchAt",lastSuccess==0?null:new Date(lastSuccess));result.put("failureCount",failures);return result;
    }
    @PreDestroy public void stop() {running=false;if(worker!=null) worker.interrupt();}
}
