package com.yupi.yudada.service;
import cn.hutool.json.JSONUtil;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.enums.ReviewStatusEnum;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.util.*;
@Service
public class ExamPersistenceService {
    @Resource private AppService apps;
    @Resource private QuestionService questions;
    @Resource private ScoringResultService results;
    @Transactional(rollbackFor = Exception.class)
    public Long save(ExamDraftService.Draft draft, User user, String name, String description, Integer appType, Integer strategy) {
        ThrowUtils.throwIf(!Integer.valueOf(0).equals(appType) || strategy == null || (strategy != 0 && strategy != 1),
                ErrorCode.PARAMS_ERROR, "文档试卷只支持得分类，请选择有效的评分方式");
        App existing = apps.getById(draft.getAppId());
        if (existing != null) {
            ThrowUtils.throwIf(!Objects.equals(existing.getUserId(), user.getId()), ErrorCode.NO_AUTH_ERROR); return existing.getId();
        }
        ScoringDataService.validateQuestions(draft.getQuestions());
        App app = new App(); app.setId(draft.getAppId()); app.setAppName(name);
        app.setAppDesc(org.apache.commons.lang3.StringUtils.isBlank(description) ? "根据上传文档生成的选择题试卷" : description);
        app.setAppType(0); app.setScoringStrategy(strategy); app.setUserId(user.getId());
        app.setReviewStatus(ReviewStatusEnum.REVIEWING.getValue()); apps.validApp(app, true);
        ThrowUtils.throwIf(!apps.save(app), ErrorCode.OPERATION_ERROR, "应用保存失败");
        Question question = new Question(); question.setAppId(app.getId()); question.setUserId(user.getId());
        question.setQuestionContent(JSONUtil.toJsonStr(draft.getQuestions()));
        ThrowUtils.throwIf(!questions.save(question), ErrorCode.OPERATION_ERROR, "题目保存失败");
        int maximum = draft.getQuestions().stream().mapToInt(q -> q.getOptions().stream()
                .mapToInt(option -> option.getScore() == null ? 0 : option.getScore()).max().orElse(0)).sum();
        Map<Integer, String> thresholds = new LinkedHashMap<>();
        thresholds.put((int)Math.ceil(maximum * 0.8), "掌握良好");
        thresholds.putIfAbsent((int)Math.ceil(maximum * 0.6), "基本掌握"); thresholds.putIfAbsent(0, "继续练习");
        for (Map.Entry<Integer, String> entry : thresholds.entrySet()) {
            ScoringResult rule = new ScoringResult(); rule.setAppId(app.getId()); rule.setUserId(user.getId());
            rule.setResultName(entry.getValue()); rule.setResultScoreRange(entry.getKey());
            rule.setResultDesc("系统按选择题实际得分匹配此结果，可由应用作者继续编辑评分规则。");
            ThrowUtils.throwIf(!results.save(rule), ErrorCode.OPERATION_ERROR, "评分规则保存失败");
        }
        return app.getId();
    }
}
