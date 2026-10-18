package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.controller.HotspotController;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.mapper.HotspotMapper;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import org.junit.jupiter.api.*;
import org.mybatis.spring.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real SQL + transactions in H2 MySQL mode; all paid providers are mocks. */
class HotspotRegressionTest {
    HotspotMapper db;HotspotContent codec;HotspotService service;HotspotCalls calls;
    DeepSeekClient chat;HotspotPaidClient web;Content demo;Editor topic;JdbcTemplate jdbc;
    final ObjectMapper json=new ObjectMapper();
    @BeforeEach void setup() throws Exception {
        DriverManagerDataSource source=new DriverManagerDataSource("jdbc:h2:mem:"+HotspotService.id()+";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa","");
        jdbc=new JdbcTemplate(source);
        for(String sql:new String(Files.readAllBytes(Paths.get("sql/hotspot_schema.sql")),StandardCharsets.UTF_8).split(";"))if(!sql.trim().isEmpty())jdbc.execute(sql);
        org.apache.ibatis.session.Configuration config=new org.apache.ibatis.session.Configuration();config.addMapper(HotspotMapper.class);
        SqlSessionFactoryBean factory=new SqlSessionFactoryBean();factory.setDataSource(source);factory.setConfiguration(config);factory.afterPropertiesSet();
        db=new SqlSessionTemplate(factory.getObject()).getMapper(HotspotMapper.class);
        TransactionTemplate transactions=new TransactionTemplate(new DataSourceTransactionManager(source));
        codec=new HotspotContent();ReflectionTestUtils.setField(codec,"validator",new QuestionJsonValidator());
        service=new HotspotService();ReflectionTestUtils.setField(service,"db",db);ReflectionTestUtils.setField(service,"codec",codec);ReflectionTestUtils.setField(service,"transactions",transactions);
        chat=mock(DeepSeekClient.class);web=mock(HotspotPaidClient.class);when(chat.modelName()).thenReturn("deepseek-flash");when(chat.generationTokenBound(anyString(),anyString(),any())).thenReturn(10000);
        calls=new HotspotCalls();ReflectionTestUtils.setField(calls,"db",db);ReflectionTestUtils.setField(calls,"codec",codec);ReflectionTestUtils.setField(calls,"topics",service);ReflectionTestUtils.setField(calls,"transactions",transactions);ReflectionTestUtils.setField(calls,"chat",chat);ReflectionTestUtils.setField(calls,"web",web);
        demo=codec.read(new String(Files.readAllBytes(Paths.get("src/main/resources/hotspot-demo.json")),StandardCharsets.UTF_8),Content.class);
        Save save=new Save();save.setContent(demo);topic=service.save(save);
    }
    Change change(){Change value=new Change();value.setId(topic.getId());value.setRevision(topic.getRevision());value.setReviewed(true);return value;}
    void publish(){topic=service.publish(change());}
    AttemptView start(){Start value=new Start();value.setTopicId(topic.getId());return service.start(value,1L);}
    AnswerRequest answers(AttemptView attempt,boolean correct) {
        AnswerRequest body=new AnswerRequest();body.setAttemptId(attempt.getId());body.setStage(attempt.getStage());body.setRequestId(HotspotService.id());
        body.setChoices(demo.getQuestions().subList((attempt.getStage()-1)*3,attempt.getStage()*3).stream().map(q->q.getOptions().stream().filter(o->Integer.valueOf(correct?1:0).equals(o.getScore())).findFirst().get().getKey()).collect(Collectors.toList()));return body;
    }
    CallRequest request(String kind) {CallRequest request=new CallRequest();request.setRequestId(HotspotService.id());request.setKind(kind);request.setTopicId(topic.getId());request.setRevision(topic.getRevision());request.setQuery("synthetic topic");request.setConfirmed(true);return request;}
    @Test void draftPublicationAndVersionSnapshotKeepAnswersPrivate() {
        assertTrue(service.list(1).isEmpty());publish();AttemptView started=start();assertEquals(3,started.getQuestions().size());
        String visible=codec.write(started);assertFalse(visible.contains("score"));assertFalse(visible.contains("evidence"));assertFalse(visible.contains("Bearer"));
        Save update=new Save();Content edited=codec.read(codec.write(demo),Content.class);edited.setTitle("新的专题标题");update.setId(topic.getId());update.setRevision(topic.getRevision());update.setContent(edited);topic=service.save(update);publish();
        assertEquals(demo.getTitle(),service.get(started.getId(),1L).getTitle());assertEquals(1,service.get(started.getId(),1L).getVersion());
        assertEquals(2,start().getVersion());assertEquals("新的专题标题",service.list(1).get(0).getTitle());
    }
    @Test void choicesSurviveReloadAndOtherUsersCannotReadOrWrite() {
        publish();AttemptView started=start();AnswerRequest body=answers(started,true);body.setChoices(Arrays.asList("A","","C"));service.saveChoices(body,1L);
        assertEquals(body.getChoices(),service.get(started.getId(),1L).getDraftChoices());assertThrows(BusinessException.class,()->service.get(started.getId(),2L));assertThrows(BusinessException.class,()->service.saveChoices(body,2L));
    }
    @Test void stageCannotBeSkippedAndFailedStagesCanRetry() {
        publish();AttemptView started=start();AnswerRequest wrong=answers(started,false);wrong.setStage(3);assertThrows(BusinessException.class,()->service.submit(wrong,1L));wrong.setStage(1);
        AttemptView failed=service.submit(wrong,1L);assertEquals(1,failed.getStage());assertFalse(failed.getResults().get(0).isPassed());
        AttemptView next=service.submit(answers(failed,true),1L);assertEquals(2,next.getStage());assertEquals(3,next.getCorrectCount());
        String review=codec.write(next.getResults());assertFalse(review.contains("8192"));assertFalse(review.contains("RFC 3339"));
    }
    @Test void duplicateSubmissionsAreIdempotentAndRewardsAreIssuedOnce() {
        publish();AttemptView current=start();AnswerRequest first=answers(current,true);current=service.submit(first,1L);assertEquals(2,service.submit(first,1L).getStage());
        first.setChoices(Arrays.asList("D","D","D"));assertThrows(BusinessException.class,()->service.submit(first,1L));
        current=service.submit(answers(current,true),1L);current=service.submit(answers(current,true),1L);assertEquals("COMPLETED",current.getStatus());assertEquals(3,current.getStars());assertTrue(current.isRewarded());
        Start replay=new Start();replay.setTopicId(topic.getId());replay.setReplay(true);current=service.start(replay,1L);
        for(int i=0;i<3;i++)current=service.submit(answers(current,true),1L);
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM hot_completion",Integer.class));verifyNoInteractions(chat,web);
    }
    @Test void offlineTopicsAreUnavailableAndPublicationRejectsBrokenEvidence() {
        publish();AttemptView started=start();service.offline(change());assertTrue(service.list(1).isEmpty());assertThrows(BusinessException.class,()->service.get(started.getId(),1L));
        Content invalid=codec.read(codec.write(demo),Content.class);invalid.getQuestions().get(0).setEvidence("凭空捏造的证据");assertThrows(BusinessException.class,()->codec.validate(invalid,true));
        Content broken=codec.read(codec.write(demo),Content.class);broken.getQuestions().get(0).getOptions().get(1).setScore(1);assertThrows(BusinessException.class,()->codec.validate(broken,true));
    }
    @Test void explicitApprovalBudgetAndRequestDeduplicationPrecedeCalls() {
        CallRequest request=request("SEARCH");request.setConfirmed(false);assertThrows(BusinessException.class,()->calls.enqueue(request,1L));verifyNoInteractions(web,chat);
        request.setConfirmed(true);CallView call=calls.enqueue(request,1L);assertEquals("QUEUED",call.getStatus());calls.enqueue(request,1L);assertEquals(1,db.budget(calls.day()).getCalls());
        ReflectionTestUtils.setField(calls,"maxCalls",1);assertThrows(BusinessException.class,()->calls.enqueue(request("SEARCH"),1L));
        assertEquals(1,db.calls().size());verify(web,times(3)).requireConfigured();verify(web,never()).search(anyString());
    }
    @Test void taskExecutionRecordsUsageAndValidationFailureDoesNotRetry() {
        CallRequest request=request("GENERATE");CallView queued=calls.enqueue(request,1L);Call call=db.call(queued.getId());assertEquals(1,db.claim(call.getId()));
        DeepSeekClient.Generated result=new DeepSeekClient.Generated();result.setText("not JSON");result.setModel("deepseek-flash");result.setInputTokens(100);result.setOutputTokens(20);
        when(chat.generateDetailed(anyString(),anyString(),anyDouble(),any())).thenReturn(result);calls.execute(call);
        Call failed=db.call(call.getId());assertEquals("FAILED",failed.getStatus());assertEquals(100,failed.getInputTokens());assertEquals(20,failed.getOutputTokens());assertNotNull(failed.getEstimatedFee());verify(chat,times(1)).generateDetailed(anyString(),anyString(),anyDouble(),any());
    }
    @Test void successfulGenerationOnlyUpdatesDraftAndCancellationSendsNothing() throws Exception {
        CallView queued=calls.enqueue(request("GENERATE"),1L);Call call=db.call(queued.getId());db.claim(call.getId());
        ObjectNode response=json.createObjectNode();response.put("grounded",true);response.set("questions",json.valueToTree(demo.getQuestions()));
        DeepSeekClient.Generated result=new DeepSeekClient.Generated();result.setText(response.toString());result.setModel("deepseek-flash");when(chat.generateDetailed(anyString(),anyString(),anyDouble(),any())).thenReturn(result);
        calls.execute(call);assertEquals("SUCCESS",db.call(call.getId()).getStatus());assertEquals("DRAFT",db.topic(topic.getId()).getStatus());assertTrue(service.list(1).isEmpty());
        CallView search=calls.enqueue(request("SEARCH"),1L);calls.cancel(search.getId());assertEquals("CANCELLED",db.call(search.getId()).getStatus());assertEquals(0,db.claim(search.getId()));verify(web,never()).search(anyString());
    }
    @Test void budgetReservationRollsBackRejectedRequestAndConcurrentDraftChangesArePreserved() {
        ReflectionTestUtils.setField(calls,"maxTokens",9999L);assertThrows(BusinessException.class,()->calls.enqueue(request("GENERATE"),1L));assertNull(db.budget(calls.day()));
        Save stale=new Save();stale.setId(topic.getId());stale.setContent(demo);stale.setRevision(topic.getRevision()-1);assertThrows(BusinessException.class,()->service.save(stale));
    }
    @Test void allAdministrativeRoutesRequireAdministratorAndUnsafeUrlsAreRejected() {
        Change unreviewed=change();unreviewed.setReviewed(false);assertThrows(BusinessException.class,()->service.publish(unreviewed));
        for(java.lang.reflect.Method method:HotspotController.class.getDeclaredMethods())if(Arrays.asList("adminTopics","save","publish","offline","budget","calls","queue","cancel","rebuild","demo").contains(method.getName()))assertEquals("admin",method.getAnnotation(AuthCheck.class).mustRole());
        for(String url:Arrays.asList("http://example.com","https://127.0.0.1","https://localhost","https://a.internal","https://user:password@example.com","https://example.com:8080"))assertThrows(BusinessException.class,()->codec.url(url));
    }
    @Test void generationCannotOverwriteAnEditedDraft() {
        Call call=db.call(calls.enqueue(request("GENERATE"),1L).getId());db.claim(call.getId());
        Content edited=codec.read(codec.write(demo),Content.class);edited.setTitle("管理员刚修改的标题");Save save=new Save();save.setId(topic.getId());save.setRevision(topic.getRevision());save.setContent(edited);service.save(save);
        ObjectNode root=json.createObjectNode();root.put("grounded",true);root.set("questions",json.valueToTree(demo.getQuestions()));
        DeepSeekClient.Generated response=new DeepSeekClient.Generated();response.setText(root.toString());when(chat.generateDetailed(anyString(),anyString(),anyDouble(),any())).thenReturn(response);
        calls.execute(call);assertEquals("SUCCESS",db.call(call.getId()).getStatus());assertNotNull(db.call(call.getId()).getErrorMessage());
        assertEquals("管理员刚修改的标题",codec.read(db.topic(topic.getId()).getDraftJson(),Content.class).getTitle());
    }
}
