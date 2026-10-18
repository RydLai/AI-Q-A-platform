package com.yupi.yudada.scoring;
import cn.hutool.json.*;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.*;
import javax.annotation.Resource;
import java.util.*;

@ScoringStrategyConfig(appType = 1, scoringStrategy = 1)
public class AiTestScoringStrategy implements ScoringStrategy {
    @Resource private ScoringDataService scoringDataService;
    @Resource private AiScoringSupport aiScoringSupport;
    @Override public UserAnswer doScore(List<String> choices, App app) {
        Question question = scoringDataService.loadQuestion(app.getId());
        List<QuestionContentDTO> questions = scoringDataService.questions(question);
        List<QuestionContentDTO.Option> selected = ScoringDataService.selected(questions, choices);
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("app", app); input.put("questions", questions);
        input.put("selectedOptions", selected); input.put("choices", choices);
        JSONObject evaluation = aiScoringSupport.evaluate(
                "你是测评评价助手。根据题目与用户实际选择的选项文字生成评价，"
                        + "只返回 {\"resultName\":\"简短评价\",\"resultDesc\":\"详细评价\"}。",
                JSONUtil.toJsonStr(input));
        UserAnswer answer = ScoringResults.answer(app, choices, null);
        answer.setResultName(evaluation.getStr("resultName"));
        answer.setResultDesc(evaluation.getStr("resultDesc"));
        return answer;
    }
}
