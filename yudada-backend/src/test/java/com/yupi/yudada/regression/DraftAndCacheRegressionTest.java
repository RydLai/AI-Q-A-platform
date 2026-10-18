package com.yupi.yudada.regression;
import com.yupi.yudada.service.*;
import com.yupi.yudada.scoring.AiScoringSupport;
import com.yupi.yudada.manager.AiManager;
import com.yupi.yudada.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.redisson.api.*;
import org.springframework.data.redis.core.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.concurrent.TimeUnit;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class DraftAndCacheRegressionTest {
 @Test void draftKeysAreNamespacedByUser(){ExamDraftService s=new ExamDraftService();String id="123456789012345678901234567890ab";assertNotEquals(s.key(1L,id),s.key(2L,id));assertThrows(BusinessException.class,()->s.key(1L,"invalid"));}
 @Test void guessedForeignSessionIsNotReadable(){ExamDraftService s=new ExamDraftService();StringRedisTemplate redis=mock(StringRedisTemplate.class);ValueOperations<String,String> ops=mock(ValueOperations.class);ReflectionTestUtils.setField(s,"redis",redis);when(redis.opsForValue()).thenReturn(ops);assertThrows(BusinessException.class,()->s.read(2L,"123456789012345678901234567890ab"));verify(ops).get("exam:session:2:123456789012345678901234567890ab");}
 @Test void cacheIncludesQuestionAndRuleVersion(){AiScoringSupport s=new AiScoringSupport();AiManager ai=mock(AiManager.class);ReflectionTestUtils.setField(s,"aiManager",ai);ReflectionTestUtils.setField(s,"locks",new Fixtures.LocalLock());when(ai.doSyncStableRequest(anyString(),anyString())).thenReturn("{\"resultName\":\"评价\",\"resultDesc\":\"解释\"}");s.evaluate("system","v1");s.evaluate("system","v1");s.evaluate("system","v2");verify(ai,times(2)).doSyncStableRequest(anyString(),anyString());}
 @Test void invalidAiOutputIsNotCached(){AiScoringSupport s=new AiScoringSupport();AiManager ai=mock(AiManager.class);ReflectionTestUtils.setField(s,"aiManager",ai);ReflectionTestUtils.setField(s,"locks",new Fixtures.LocalLock());when(ai.doSyncStableRequest(anyString(),anyString())).thenReturn("{}");assertThrows(BusinessException.class,()->s.evaluate("s","q"));assertThrows(BusinessException.class,()->s.evaluate("s","q"));verify(ai,times(2)).doSyncStableRequest(anyString(),anyString());}
 @Test void lockContentionThrowsWithoutRunningWork()throws Exception {ResourceLockService s=new ResourceLockService();RedissonClient client=mock(RedissonClient.class);RLock lock=mock(RLock.class);ReflectionTestUtils.setField(s,"redissonClient",client);when(client.getLock(anyString())).thenReturn(lock);when(lock.tryLock(3,TimeUnit.SECONDS)).thenReturn(false);assertThrows(BusinessException.class,()->s.withLock("test",()->{fail("不能在未持锁时执行");return null;}));verify(lock,never()).unlock();}
 @Test void watchdogLockIsReleasedAfterFailure()throws Exception {ResourceLockService s=new ResourceLockService();RedissonClient client=mock(RedissonClient.class);RLock lock=mock(RLock.class);ReflectionTestUtils.setField(s,"redissonClient",client);when(client.getLock(anyString())).thenReturn(lock);when(lock.tryLock(3,TimeUnit.SECONDS)).thenReturn(true);when(lock.isHeldByCurrentThread()).thenReturn(true);assertThrows(BusinessException.class,()->s.withLock("test",()->{throw new BusinessException(com.yupi.yudada.common.ErrorCode.OPERATION_ERROR);}));verify(lock).unlock();}
}
