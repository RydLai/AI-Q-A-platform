package com.yupi.yudada.job;
import com.yupi.yudada.service.*;
import com.yupi.yudada.mapper.SearchTaskMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.util.*;
@Component @Slf4j
public class SiteSearchSyncJob {
    @Resource private SiteSearchIndex index;
    @Resource private SiteSearchStore store;
    @Resource private SearchTaskMapper tasks;
    @Value("${search.sync.enabled:true}") private boolean enabled=true;
    private volatile long lastSuccess=0;
    private volatile String lastError;
    private long nextAttempt=0,nextCleanup=0;
    @Scheduled(initialDelay=3000,fixedDelay=1000)
    public void tick() {
        if(!enabled || System.currentTimeMillis()<nextAttempt)return;
        try {
            if(!store.ready())index.rebuild();index.synchronize();lastSuccess=System.currentTimeMillis();lastError=null;
            if(lastSuccess>nextCleanup){store.cleanupOldGenerations();nextCleanup=lastSuccess+300000;}
        }catch(Exception error){lastError=error.getClass().getSimpleName();nextAttempt=System.currentTimeMillis()+10000;log.warn("Site search sync will retry: {}",lastError);}
    }
    public Map<String,Object> status() {
        Map<String,Object> status=new LinkedHashMap<>();status.put("enabled",enabled);status.put("lastSuccess",lastSuccess);status.put("lastError",lastError);status.put("pendingTasks",tasks.count());return status;
    }
}
