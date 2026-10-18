package com.yupi.yudada.service;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import org.redisson.api.*;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

@Service
@lombok.extern.slf4j.Slf4j
public class ResourceLockService {
    @Resource private RedissonClient redissonClient;
    @FunctionalInterface public interface Work<T> { T run() throws Exception; }
    public <T> T withLock(String key, Work<T> work) {
        RLock lock = redissonClient.getLock("yudada:lock:" + key);
        boolean acquired = false;
        try {
            // 不指定固定租期，使用 Redisson watchdog 延长仍在执行的任务。
            acquired = lock.tryLock(3, TimeUnit.SECONDS);
            if (!acquired) throw new BusinessException(ErrorCode.OPERATION_ERROR, "请求正在处理，请稍后重试");
            return work.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请求已中断");
        } catch (BusinessException e) { throw e; }
        catch (Exception e) { log.error("处理失败，资源 {}", key, e); throw new BusinessException(ErrorCode.OPERATION_ERROR, "处理失败，请重试"); }
        finally { if (acquired && lock.isHeldByCurrentThread()) lock.unlock(); }
    }
}
