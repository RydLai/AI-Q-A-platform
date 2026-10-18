package com.yupi.yudada.service;
import cn.hutool.core.util.IdUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.userAnswer.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.scoring.ScoringStrategyExecutor;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;

@Service
public class AnswerSubmissionService {
    @Resource private UserAnswerService answers;
    @Resource private UserService users;
    @Resource private AppAccessService access;
    @Resource private ScoringStrategyExecutor scorer;
    @Resource private ResourceLockService locks;
    @Resource private AiRequestLimiter limiter;

    public Long submit(UserAnswerAddRequest body, User user) {
        ThrowUtils.throwIf(body == null || body.getAppId() == null, ErrorCode.PARAMS_ERROR);
        Long id = body.getId() == null ? IdUtil.getSnowflakeNextId() : body.getId();
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR, "提交编号无效");
        return locks.withLock("answer:" + id, () -> {
            UserAnswer existing = answers.getById(id);
            if (existing != null) {
                requireOwner(existing, user);
                ThrowUtils.throwIf(!Objects.equals(existing.getAppId(), body.getAppId())
                        || !Objects.equals(existing.getChoices(), JSONUtil.toJsonStr(body.getChoices())),
                        ErrorCode.PARAMS_ERROR, "提交编号已用于另一份答案");
                return existing.getId();
            }
            App app = access.requireRead(body.getAppId(), user);
            if (Integer.valueOf(1).equals(app.getScoringStrategy())) limiter.acquire(user.getId());
            // 先完成评分，再进行一次完整写入；模型调用期间不占用数据库事务。
            UserAnswer scored = scorer.doScore(body.getChoices(), app);
            ThrowUtils.throwIf(scored == null, ErrorCode.OPERATION_ERROR, "评分未完成，请重试");
            scored.setId(id); scored.setUserId(user.getId()); scored.setAppId(app.getId());
            ThrowUtils.throwIf(!answers.save(scored), ErrorCode.OPERATION_ERROR, "结果保存失败，请重试");
            return id;
        });
    }

    public boolean edit(Long id, Long appId, List<String> choices, User user) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR);
        return locks.withLock("answer:" + id, () -> {
            UserAnswer old = answers.getById(id);
            ThrowUtils.throwIf(old == null, ErrorCode.NOT_FOUND_ERROR);
            requireOwner(old, user);
            ThrowUtils.throwIf(appId != null && !Objects.equals(appId, old.getAppId()),
                    ErrorCode.PARAMS_ERROR, "不能修改答案所属应用");
            App app = access.requireRead(old.getAppId(), user);
            if (Integer.valueOf(1).equals(app.getScoringStrategy())) limiter.acquire(user.getId());
            UserAnswer scored = scorer.doScore(choices, app);
            ThrowUtils.throwIf(scored == null, ErrorCode.OPERATION_ERROR, "评分未完成");
            scored.setId(id);
            // resultId/resultPicture 可能由有值变为空，需要显式更新而不是忽略 null。
            boolean updated = answers.update(Wrappers.<UserAnswer>lambdaUpdate()
                    .eq(UserAnswer::getId, id).eq(UserAnswer::getAppId, old.getAppId())
                    .set(UserAnswer::getChoices, scored.getChoices())
                    .set(UserAnswer::getAppType, scored.getAppType())
                    .set(UserAnswer::getScoringStrategy, scored.getScoringStrategy())
                    .set(UserAnswer::getResultId, scored.getResultId())
                    .set(UserAnswer::getResultName, scored.getResultName())
                    .set(UserAnswer::getResultDesc, scored.getResultDesc())
                    .set(UserAnswer::getResultPicture, scored.getResultPicture())
                    .set(UserAnswer::getResultScore, scored.getResultScore()));
            ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR);
            return true;
        });
    }

    public void requireOwner(UserAnswer answer, User user) {
        ThrowUtils.throwIf(user == null || (!Objects.equals(answer.getUserId(), user.getId()) && !users.isAdmin(user)),
                ErrorCode.NO_AUTH_ERROR);
    }
    public boolean delete(Long id, User user) {
        ThrowUtils.throwIf(id==null || id<=0,ErrorCode.PARAMS_ERROR);
        return locks.withLock("answer:"+id,()->{
            UserAnswer answer=answers.getById(id);
            ThrowUtils.throwIf(answer==null,ErrorCode.NOT_FOUND_ERROR);requireOwner(answer,user);
            ThrowUtils.throwIf(!answers.removeById(id),ErrorCode.OPERATION_ERROR);return true;
        });
    }
}
