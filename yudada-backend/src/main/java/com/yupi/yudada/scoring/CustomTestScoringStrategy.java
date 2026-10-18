package com.yupi.yudada.scoring;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.*;
import javax.annotation.Resource;
import java.util.*;

@ScoringStrategyConfig(appType = 1, scoringStrategy = 0)
public class CustomTestScoringStrategy implements ScoringStrategy {
    @Resource private ScoringDataService scoringDataService;
    @Resource private ScoringResultService scoringResultService;
    @Override public UserAnswer doScore(List<String> choices, App app) {
        Question question = scoringDataService.loadQuestion(app.getId());
        List<QuestionContentDTO.Option> selected = ScoringDataService.selected(scoringDataService.questions(question), choices);
        Map<String, Integer> counts = new HashMap<>();
        for (QuestionContentDTO.Option option : selected) {
            ThrowUtils.throwIf(option.getResult() == null || option.getResult().trim().isEmpty(),
                    ErrorCode.PARAMS_ERROR, "测评选项尚未配置属性");
            counts.merge(option.getResult(), 1, Integer::sum);
        }
        List<ScoringResult> rules = scoringResultService.list(Wrappers.<ScoringResult>lambdaQuery()
                .eq(ScoringResult::getAppId, app.getId()).orderByAsc(ScoringResult::getId));
        ThrowUtils.throwIf(rules == null || rules.isEmpty(), ErrorCode.NOT_FOUND_ERROR, "该应用尚未设置测评结果");
        ScoringResult best = rules.get(0);
        int bestScore = -1;
        for (ScoringResult rule : rules) {
            List<String> attributes = JSONUtil.toList(rule.getResultProp(), String.class);
            ThrowUtils.throwIf(attributes == null || attributes.isEmpty(), ErrorCode.PARAMS_ERROR, "测评结果属性不能为空");
            int score = attributes.stream().distinct().mapToInt(prop -> counts.getOrDefault(prop, 0)).sum();
            if (score > bestScore) { bestScore = score; best = rule; }
        }
        return ScoringResults.answer(app, choices, best);
    }
}
