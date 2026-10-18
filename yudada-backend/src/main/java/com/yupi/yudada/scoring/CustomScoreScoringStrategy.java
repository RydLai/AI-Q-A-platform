package com.yupi.yudada.scoring;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.*;
import javax.annotation.Resource;
import java.util.List;

@ScoringStrategyConfig(appType = 0, scoringStrategy = 0)
public class CustomScoreScoringStrategy implements ScoringStrategy {
    @Resource private ScoringDataService scoringDataService;
    @Resource private ScoringResultService scoringResultService;
    @Override public UserAnswer doScore(List<String> choices, App app) {
        Question question = scoringDataService.loadQuestion(app.getId());
        int total = ScoringDataService.totalScore(ScoringDataService.selected(scoringDataService.questions(question), choices));
        List<ScoringResult> rules = scoringResultService.list(Wrappers.<ScoringResult>lambdaQuery()
                .eq(ScoringResult::getAppId, app.getId()));
        UserAnswer answer = ScoringResults.answer(app, choices, ScoringResults.matchScore(rules, total));
        answer.setResultScore(total);
        return answer;
    }
}
