package com.yupi.yudada.job;

import com.yupi.yudada.mapper.HotspotMapper;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.Call;
import com.yupi.yudada.service.HotspotCalls;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import javax.annotation.Resource;
import javax.annotation.PreDestroy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Durable explicit approvals; single worker; interrupted work is never auto-replayed. */
@Component @lombok.extern.slf4j.Slf4j
public class HotspotJob {
    @Resource private HotspotMapper db;
    @Resource private HotspotCalls calls;
    private final AtomicBoolean busy=new AtomicBoolean();
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread thread=new Thread(r,"hotspot-worker");thread.setDaemon(true);return thread;});
    private long nextAttempt;
    @Scheduled(initialDelay=15000,fixedDelay=5000)
    public void tick() {
        if(System.currentTimeMillis()<nextAttempt || !busy.compareAndSet(false,true))return;
        try {
            db.recover();Call call=db.next();
            if(call==null || db.claim(call.getId())!=1){busy.set(false);return;}
            worker.submit(()->{try{calls.execute(call);}catch(Exception e){log.warn("Hotspot task state could not be saved; no retry will be sent");}finally{busy.set(false);}});
        }catch(Exception e){busy.set(false);nextAttempt=System.currentTimeMillis()+60000;log.warn("Hotspot queue unavailable: {}",e.getClass().getSimpleName());}
    }
    @PreDestroy public void close(){worker.shutdownNow();}
}
