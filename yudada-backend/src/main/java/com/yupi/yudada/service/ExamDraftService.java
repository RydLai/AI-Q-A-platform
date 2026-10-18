package com.yupi.yudada.service;
import cn.hutool.core.util.IdUtil;
import cn.hutool.json.JSONUtil;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import lombok.Data;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.concurrent.TimeUnit;
@Service
public class ExamDraftService {
    @Resource private StringRedisTemplate redis;
    public String create(Long userId) {
        String sessionId = IdUtil.fastSimpleUUID();
        Draft draft = new Draft(); draft.setUserId(userId); draft.setAppId(IdUtil.getSnowflakeNextId());
        draft.setQuestions(new ArrayList<>()); write(userId, sessionId, draft); return sessionId;
    }
    public String key(Long userId, String sessionId) {
        ThrowUtils.throwIf(userId == null || sessionId == null || !sessionId.matches("[a-fA-F0-9]{32}"), ErrorCode.PARAMS_ERROR, "会话编号无效");
        return "exam:session:" + userId + ":" + sessionId;
    }
    public Draft read(Long userId, String sessionId) {
        String value = redis.opsForValue().get(key(userId, sessionId));
        ThrowUtils.throwIf(value == null, ErrorCode.NOT_FOUND_ERROR, "会话不存在或已过期");
        Draft draft = JSONUtil.toBean(value, Draft.class);
        ThrowUtils.throwIf(!Objects.equals(userId, draft.getUserId()), ErrorCode.NO_AUTH_ERROR); return draft;
    }
    public void write(Long userId, String sessionId, Draft draft) {
        redis.opsForValue().set(key(userId, sessionId), JSONUtil.toJsonStr(draft), 30, TimeUnit.MINUTES);
    }
    public boolean delete(Long userId, String sessionId) {
        read(userId, sessionId); return Boolean.TRUE.equals(redis.delete(key(userId, sessionId)));
    }
    @Data public static class Draft {
        private Long userId; private Long appId; private boolean saved; private List<QuestionContentDTO> questions;
    }
}
