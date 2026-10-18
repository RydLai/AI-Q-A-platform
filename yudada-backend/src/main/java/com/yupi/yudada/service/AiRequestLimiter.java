package com.yupi.yudada.service;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;

@Service
public class AiRequestLimiter {
    private static final DefaultRedisScript<Long> INCREMENT = new DefaultRedisScript<>(
            "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]); end; return n", Long.class);
    @Resource private StringRedisTemplate redis;
    @Value("${ai.limit.per-minute:10}") private int perMinute;
    @Value("${ai.limit.per-day:200}") private int perDay;
    public void acquire(Long userId) {
        long minute = System.currentTimeMillis() / 60000;
        check("ai:limit:minute:" + userId + ":" + minute, 120, perMinute);
        check("ai:limit:day:" + userId + ":" + LocalDate.now(ZoneId.of("Asia/Shanghai")), 172800, perDay);
    }
    private void check(String key, int expiry, int limit) {
        Long count = redis.execute(INCREMENT, Collections.singletonList(key), String.valueOf(expiry));
        ThrowUtils.throwIf(count == null || count > limit, ErrorCode.FORBIDDEN_ERROR, "AI 调用次数已达限额，请稍后再试");
    }
}
