package com.yupi.yudada.regression;

import cn.hutool.json.JSONUtil;
import com.yupi.yudada.config.AIConfig;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.scoring.*;
import com.yupi.yudada.service.*;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiStrategyRegressionTest {
    @Test void standaloneGenerationNeverReusesAnotherRequestsDocument() {
        List<String> requests=new ArrayList<>();
        ChatLanguageModel model=messages->{requests.add(messages.toString());return Response.from(AiMessage.from("[]"));};
        AiExamGenerator generator=new AIConfig().aiExamGenerator(model);
        generator.generateQuestions("DOCUMENT_ONE_SECRET");
        generator.generateQuestions("DOCUMENT_TWO_SECRET");
        assertEquals(2,requests.size());
        assertFalse(requests.get(1).contains("DOCUMENT_ONE_SECRET"));
        assertTrue(requests.get(1).contains("DOCUMENT_TWO_SECRET"));
    }
    @Test void testStrategyPassesTheChosenOptionTextToAi() {
        ScoringDataService data=mock(ScoringDataService.class);
        AiScoringSupport ai=mock(AiScoringSupport.class);
        AiTestScoringStrategy strategy=new AiTestScoringStrategy();
        ReflectionTestUtils.setField(strategy,"scoringDataService",data);
        ReflectionTestUtils.setField(strategy,"aiScoringSupport",ai);
        Question q=new Question();when(data.loadQuestion(10L)).thenReturn(q);when(data.questions(q)).thenReturn(Fixtures.questions());
        when(ai.evaluate(anyString(),anyString())).thenReturn(JSONUtil.parseObj("{\"resultName\":\"评价\",\"resultDesc\":\"解释\"}"));
        strategy.doScore(Arrays.asList("A","B"),Fixtures.app());
        ArgumentCaptor<String> snapshot=ArgumentCaptor.forClass(String.class);
        verify(ai).evaluate(anyString(),snapshot.capture());
        List<Map> selected=JSONUtil.parseObj(snapshot.getValue()).getJSONArray("selectedOptions").toList(Map.class);
        assertEquals("选项一",selected.get(0).get("value"));assertEquals("选项二",selected.get(1).get("value"));
    }
    @Test void numericScoreAndRuleAreComputedByJavaEvenIfAiInventsAValue() {
        ScoringDataService data=mock(ScoringDataService.class);ScoringResultService rules=mock(ScoringResultService.class);AiScoringSupport ai=mock(AiScoringSupport.class);
        AiScoreScoringStrategy strategy=new AiScoreScoringStrategy();
        ReflectionTestUtils.setField(strategy,"scoringDataService",data);ReflectionTestUtils.setField(strategy,"scoringResultService",rules);ReflectionTestUtils.setField(strategy,"aiScoringSupport",ai);
        Question q=new Question();when(data.loadQuestion(10L)).thenReturn(q);when(data.questions(q)).thenReturn(Fixtures.questions());
        when(rules.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(Arrays.asList(Fixtures.rule(1,2,null),Fixtures.rule(2,0,null)));
        when(ai.evaluate(anyString(),anyString())).thenReturn(JSONUtil.parseObj("{\"resultName\":\"夸大结果\",\"resultDesc\":\"解释\",\"resultScore\":999}"));
        UserAnswer result=strategy.doScore(Arrays.asList("B","A"),Fixtures.app());
        assertEquals(0,result.getResultScore());assertEquals(2L,result.getResultId());assertEquals("结果2",result.getResultName());
    }
}
