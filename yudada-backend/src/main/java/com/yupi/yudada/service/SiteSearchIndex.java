package com.yupi.yudada.service;

import cn.hutool.json.JSONUtil;
import com.yupi.yudada.mapper.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.dto.search.SearchModels.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

@Service @Slf4j
public class SiteSearchIndex {
    @Resource private SiteSearchStore store;
    @Resource private SearchSourceMapper source;
    @Resource private SearchTaskMapper tasks;
    @Resource private AppService apps;
    @Resource private ResourceLockService locks;
    public static Document convert(App app,Question question) {
        if(app==null || !Integer.valueOf(1).equals(app.getReviewStatus()) || Integer.valueOf(1).equals(app.getIsDelete()))return null;
        Document doc=new Document();doc.setAppId(app.getId());doc.setAppName(app.getAppName());doc.setAppDesc(app.getAppDesc());
        doc.setReviewStatus(1);doc.setIsDelete(0);doc.setUpdateTime(app.getUpdateTime()==null?0:app.getUpdateTime().getTime());
        StringBuilder body=new StringBuilder();
        if(question!=null)try {
            for(QuestionContentDTO q:JSONUtil.toList(question.getQuestionContent(),QuestionContentDTO.class)) {
                if(q==null || q.getTitle()==null)continue;doc.getQuestionTitles().add(q.getTitle());body.append(q.getTitle()).append(' ');
                if(q.getOptions()!=null)for(QuestionContentDTO.Option option:q.getOptions())if(option!=null && option.getValue()!=null)body.append(option.getValue()).append(' ');
            }
            if(question.getUpdateTime()!=null)doc.setUpdateTime(Math.max(doc.getUpdateTime(),question.getUpdateTime().getTime()));
        }catch(Exception error){doc.getQuestionTitles().clear();body.setLength(0);log.warn("Skipping malformed question text for search app {}",app.getId());}
        doc.setQuestionText(body.toString().trim());return doc;
    }
    private Map<Long,Document> documents(List<App> appList) {
        List<Long> ids=appList.stream().map(App::getId).collect(Collectors.toList());
        Map<Long,Question> latest=new HashMap<>();if(!ids.isEmpty())for(Question question:source.latestQuestions(ids))latest.put(question.getAppId(),question);
        Map<Long,Document> result=new LinkedHashMap<>();for(App app:appList)result.put(app.getId(),convert(app,latest.get(app.getId())));return result;
    }
    public long rebuild() {
        return locks.withLock("site-search-index",()->{
            String generation=store.createGeneration();boolean published=false;long count=0,after=0;
            try {
                while(true) {
                    List<App> batch=source.scan(after,100);if(batch.isEmpty())break;
                    Map<Long,Document> docs=documents(batch);docs.values().removeIf(Objects::isNull);
                    if(store.write(generation,docs).size()!=docs.size())throw new IllegalStateException("Search bulk rebuild failed");
                    count+=docs.size();after=batch.get(batch.size()-1).getId();
                }
                store.publish(generation);published=true;return count;
            }finally{if(!published)store.discardGeneration(generation);}
        });
    }
    public int synchronize() {
        return locks.withLock("site-search-index",()->{
            List<Task> batch=tasks.pending(50);if(batch.isEmpty())return 0;
            List<Long> ids=batch.stream().map(Task::getAppId).collect(Collectors.toList());
            Map<Long,Document> docs=documents(new ArrayList<>(apps.listByIds(ids)));
            for(Long id:ids)docs.putIfAbsent(id,null);
            Set<Long> success;
            try {success=store.write(store.alias(),docs);}
            catch(Exception error){for(Task task:batch)tasks.failed(task.getAppId(),task.getVersion());throw error;}
            for(Task task:batch) {
                if(success.contains(task.getAppId()))tasks.acknowledge(task.getAppId(),task.getVersion());
                else tasks.failed(task.getAppId(),task.getVersion());
            }
            if(success.size()!=batch.size())throw new IllegalStateException("Search bulk synchronization partially failed");
            return success.size();
        });
    }
}
