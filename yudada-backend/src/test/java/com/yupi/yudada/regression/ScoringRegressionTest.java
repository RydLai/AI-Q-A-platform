package com.yupi.yudada.regression;
import com.yupi.yudada.scoring.*;
import com.yupi.yudada.service.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class ScoringRegressionTest {
  ScoringDataService data;ScoringResultService rules;
  @BeforeEach void init() {
    data=mock(ScoringDataService.class);rules=mock(ScoringResultService.class);
    Question q=new Question();when(data.loadQuestion(10L)).thenReturn(q);when(data.questions(q)).thenReturn(Fixtures.questions());
  }
  @Test void scoresOnlyEachQuestionsOwnChoice() {
    CustomScoreScoringStrategy strategy=new CustomScoreScoringStrategy();ReflectionTestUtils.setField(strategy,"scoringDataService",data);ReflectionTestUtils.setField(strategy,"scoringResultService",rules);
    when(rules.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(Arrays.asList(Fixtures.rule(1,2,null),Fixtures.rule(2,0,null)));
    assertEquals(2,strategy.doScore(Arrays.asList("A","B"),Fixtures.app()).getResultScore());
    assertEquals(0,strategy.doScore(Arrays.asList("B","A"),Fixtures.app()).getResultScore());
    assertEquals(1,strategy.doScore(Arrays.asList("A","A"),Fixtures.app()).getResultScore());
  }
  @Test void repeatedKeysDoNotCountAgainstOtherQuestions() {
    assertEquals(1,ScoringDataService.totalScore(ScoringDataService.selected(Fixtures.questions(),Arrays.asList("A","A"))));
  }
  @Test void rejectsMissingAnswers() {assertThrows(BusinessException.class,()->ScoringDataService.selected(Fixtures.questions(),Collections.singletonList("A")));}
  @Test void rejectsUnknownOption() {assertThrows(BusinessException.class,()->ScoringDataService.selected(Fixtures.questions(),Arrays.asList("A","C")));}
  @Test void rejectsDuplicateOptionKeys() {Fixtures.questions().get(0).getOptions().get(1).setKey("A");
    java.util.List<com.yupi.yudada.model.dto.question.QuestionContentDTO> qs=Fixtures.questions();qs.get(0).getOptions().get(1).setKey("A");
    assertThrows(BusinessException.class,()->ScoringDataService.validateQuestions(qs));}
  @Test void belowAllThresholdsGetsLowestRule() {
    ScoringResult low=Fixtures.rule(1,10,null),high=Fixtures.rule(2,20,null);
    assertSame(low,ScoringResults.matchScore(Arrays.asList(high,low),0));assertSame(high,ScoringResults.matchScore(Arrays.asList(low,high),20));
  }
  @Test void testAttributesUseSelectedOptionsOnly() {
    CustomTestScoringStrategy strategy=new CustomTestScoringStrategy();ReflectionTestUtils.setField(strategy,"scoringDataService",data);ReflectionTestUtils.setField(strategy,"scoringResultService",rules);
    when(rules.list(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(Arrays.asList(Fixtures.rule(1,0,"[\"Y\"]"),Fixtures.rule(2,0,"[\"X\"]")));
    assertEquals(2L,strategy.doScore(Arrays.asList("A","B"),Fixtures.app()).getResultId());
    assertEquals(1L,strategy.doScore(Arrays.asList("B","A"),Fixtures.app()).getResultId());
  }
}
