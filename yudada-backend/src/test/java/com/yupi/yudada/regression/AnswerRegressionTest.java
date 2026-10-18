package com.yupi.yudada.regression;
import com.yupi.yudada.service.*;
import com.yupi.yudada.scoring.ScoringStrategyExecutor;
import com.yupi.yudada.model.dto.userAnswer.UserAnswerAddRequest;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.common.ErrorCode;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
class AnswerRegressionTest {
 @BeforeAll static void metadata(){com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(),"test"),UserAnswer.class);}
 AnswerSubmissionService service;UserAnswerService answers;ScoringStrategyExecutor scorer;AppAccessService access;AiRequestLimiter limiter;
 @BeforeEach void init(){service=new AnswerSubmissionService();answers=mock(UserAnswerService.class);scorer=mock(ScoringStrategyExecutor.class);access=mock(AppAccessService.class);limiter=mock(AiRequestLimiter.class);
  ReflectionTestUtils.setField(service,"answers",answers);ReflectionTestUtils.setField(service,"scorer",scorer);ReflectionTestUtils.setField(service,"access",access);ReflectionTestUtils.setField(service,"users",mock(UserService.class));ReflectionTestUtils.setField(service,"locks",new Fixtures.LocalLock());ReflectionTestUtils.setField(service,"limiter",limiter);when(access.requireRead(eq(10L),any(User.class))).thenReturn(Fixtures.app());
 }
 UserAnswerAddRequest body(){UserAnswerAddRequest b=new UserAnswerAddRequest();b.setId(99L);b.setAppId(10L);b.setChoices(Arrays.asList("A","B"));return b;}
 UserAnswer stored(){UserAnswer a=new UserAnswer();a.setId(99L);a.setUserId(1L);a.setAppId(10L);a.setChoices("[\"A\",\"B\"]");return a;}
 @Test void scoringFailureLeavesNoPartialAnswer()throws Exception {when(scorer.doScore(anyList(),any(App.class))).thenThrow(new BusinessException(ErrorCode.OPERATION_ERROR));assertThrows(BusinessException.class,()->service.submit(body(),Fixtures.user(1)));verify(answers,never()).save(any());}
 @Test void successfulSubmissionPersistsCompleteResultOnce()throws Exception {UserAnswer a=stored();a.setResultScore(2);a.setResultName("优秀");when(scorer.doScore(anyList(),any(App.class))).thenReturn(a);when(answers.save(a)).thenReturn(true);assertEquals(99L,service.submit(body(),Fixtures.user(1)));verify(answers).save(argThat(x->x.getResultScore()==2&&x.getUserId()==1L));}
 @Test void sameIdSamePayloadDoesNotRescoreOrCharge() {when(answers.getById(99L)).thenReturn(stored());assertEquals(99L,service.submit(body(),Fixtures.user(1)));verifyNoInteractions(scorer,limiter);verify(answers,never()).save(any());}
 @Test void sameIdDifferentPayloadIsRejected(){when(answers.getById(99L)).thenReturn(stored());UserAnswerAddRequest b=body();b.setChoices(Arrays.asList("B","A"));assertThrows(BusinessException.class,()->service.submit(b,Fixtures.user(1)));verifyNoInteractions(scorer);}
 @Test void foreignAnswerCannotBeReadOrReused(){when(answers.getById(99L)).thenReturn(stored());assertThrows(BusinessException.class,()->service.submit(body(),Fixtures.user(2)));verifyNoInteractions(scorer);}
 @Test void editRegradesBeforeUpdating()throws Exception {when(answers.getById(99L)).thenReturn(stored());when(scorer.doScore(anyList(),any(App.class))).thenReturn(stored());when(answers.update(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(true);assertTrue(service.edit(99L,10L,Arrays.asList("B","A"),Fixtures.user(1)));verify(scorer).doScore(eq(Arrays.asList("B","A")),any(App.class));verify(answers).update(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));}
 @Test void failedEditKeepsPreviousResult()throws Exception {when(answers.getById(99L)).thenReturn(stored());when(scorer.doScore(anyList(),any(App.class))).thenThrow(new BusinessException(ErrorCode.OPERATION_ERROR));assertThrows(BusinessException.class,()->service.edit(99L,10L,Arrays.asList("B","A"),Fixtures.user(1)));verify(answers,never()).update(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));}
}
