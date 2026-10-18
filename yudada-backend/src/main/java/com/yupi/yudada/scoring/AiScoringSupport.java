package com.yupi.yudada.scoring;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.*;
import com.github.benmanes.caffeine.cache.*;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.manager.AiManager;
import com.yupi.yudada.service.ResourceLockService;
import com.yupi.yudada.utils.AiJsonUtils;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

@Service
public class AiScoringSupport {
    @Resource private ResourceLockService locks;
    @Resource private AiManager aiManager;
    private final Cache<String, String> cache = Caffeine.newBuilder()
            .maximumSize(1000).expireAfterWrite(5, TimeUnit.MINUTES).build();

    public JSONObject evaluate(String system, String completeSnapshot) {
        String key = DigestUtil.sha256Hex(system + "\n" + completeSnapshot);
        String hit = cache.getIfPresent(key);
        if (hit != null) return JSONUtil.parseObj(hit);
        return locks.withLock("ai-score:" + key, () -> {
            String cached = cache.getIfPresent(key);
            if (cached != null) return JSONUtil.parseObj(cached);
            JSONObject result = JSONUtil.parseObj(AiJsonUtils.extract(
                    aiManager.doSyncStableRequest(system, completeSnapshot), false));
            ThrowUtils.throwIf(result.getStr("resultName") == null || result.getStr("resultDesc") == null
                    || result.getStr("resultName").trim().isEmpty() || result.getStr("resultDesc").trim().isEmpty(),
                    ErrorCode.OPERATION_ERROR, "AI 返回的评价不完整");
            cache.put(key, result.toString());
            return result;
        });
    }
}
