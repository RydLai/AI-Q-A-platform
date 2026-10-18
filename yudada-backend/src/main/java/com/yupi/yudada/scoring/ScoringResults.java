package com.yupi.yudada.scoring;

import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.entity.*;
import cn.hutool.json.JSONUtil;
import java.util.*;

public final class ScoringResults {
    private ScoringResults() {}
    public static ScoringResult matchScore(List<ScoringResult> rules, int score) {
        ThrowUtils.throwIf(rules == null || rules.isEmpty(), ErrorCode.NOT_FOUND_ERROR, "该应用尚未设置评分结果");
        List<ScoringResult> sorted = new ArrayList<>(rules);
        ThrowUtils.throwIf(sorted.stream().anyMatch(rule -> rule.getResultScoreRange() == null),
                ErrorCode.PARAMS_ERROR, "评分门槛不能为空");
        sorted.sort(Comparator.comparing(ScoringResult::getResultScoreRange).reversed()
                .thenComparing(rule -> rule.getId() == null ? 0L : rule.getId()));
        return sorted.stream().filter(rule -> score >= rule.getResultScoreRange()).findFirst()
                .orElse(sorted.get(sorted.size() - 1));
    }
    public static UserAnswer answer(App app, List<String> choices, ScoringResult result) {
        UserAnswer answer = new UserAnswer();
        answer.setAppId(app.getId());
        answer.setAppType(app.getAppType());
        answer.setScoringStrategy(app.getScoringStrategy());
        answer.setChoices(JSONUtil.toJsonStr(choices));
        if (result != null) {
            answer.setResultId(result.getId());
            answer.setResultName(result.getResultName());
            answer.setResultDesc(result.getResultDesc());
            answer.setResultPicture(result.getResultPicture());
        }
        return answer;
    }
}
