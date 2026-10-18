package com.yupi.yudada.scoring;
import cn.hutool.json.*;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.*;
import javax.annotation.Resource;
import java.util.*;

@ScoringStrategyConfig(appType = 0, scoringStrategy = 1)
public class AiScoreScoringStrategy implements ScoringStrategy {
    @Resource private ScoringDataService scoringDataService;
    @Resource private ScoringResultService scoringResultService;
    @Resource private AiScoringSupport aiScoringSupport;

    @Override public UserAnswer doScore(List<String> choices, App app) {
        Question question = scoringDataService.loadQuestion(app.getId());
        List<QuestionContentDTO> questions = scoringDataService.questions(question);
        int score = ScoringDataService.totalScore(ScoringDataService.selected(questions, choices));
        List<ScoringResult> rules = scoringResultService.list(Wrappers.<ScoringResult>lambdaQuery()
                .eq(ScoringResult::getAppId, app.getId()).orderByAsc(ScoringResult::getId));
        ScoringResult rule = rules == null || rules.isEmpty() ? null : ScoringResults.matchScore(rules, score);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("app", app); input.put("questions", questions); input.put("choices", choices);
        input.put("rules", rules); input.put("verifiedScore", score);
        JSONObject evaluation = aiScoringSupport.evaluate(
                "你是答题评价助手。分数已由系统计算，不得更改。根据题目、用户选择和 verifiedScore 解释表现，"
                        + "只返回 {\"resultName\":\"简短评价\",\"resultDesc\":\"详细评价\"}。",
                JSONUtil.toJsonStr(input));
        UserAnswer answer = ScoringResults.answer(app, choices, rule);
        if (rule == null) answer.setResultName(evaluation.getStr("resultName"));
        answer.setResultDesc(evaluation.getStr("resultDesc"));
        answer.setResultScore(score);
        return answer;
    }
}
