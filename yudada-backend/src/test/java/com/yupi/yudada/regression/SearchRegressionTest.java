package com.yupi.yudada.regression;
import com.alibaba.otter.canal.protocol.CanalEntry;
import com.yupi.yudada.job.CanalClient;
import com.yupi.yudada.service.QuestionIndexService;
import com.yupi.yudada.model.entity.Question;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.*;
import java.util.*;
import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.protocol.Message;
import com.yupi.yudada.service.ResourceLockService;
import com.yupi.yudada.service.SearchTaskQueue;
import org.springframework.data.elasticsearch.core.ElasticsearchRestTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class SearchRegressionTest {
 static class RetryClient extends CanalClient {
   Queue<CanalConnector> connectors=new ArrayDeque<>();
   @Override protected CanalConnector newConnector(){return connectors.remove();}
   @Override protected void pause(long millis){}
 }
 @Test void reconnectsAfterFailureAndNeverAcknowledgesEmptyBatch() throws Exception {
   RetryClient client=new RetryClient();CanalConnector first=mock(CanalConnector.class),second=mock(CanalConnector.class);
   client.connectors.add(first);client.connectors.add(second);ReflectionTestUtils.setField(client,"enabled",true);ReflectionTestUtils.setField(client,"locks",new Fixtures.LocalLock());
   doThrow(new RuntimeException("模拟断线")).when(first).connect();
   Message empty=new Message(-1,Collections.emptyList()),batch=new Message(42,Collections.singletonList(CanalEntry.Entry.newBuilder().setEntryType(CanalEntry.EntryType.TRANSACTIONBEGIN).build()));
   when(second.getWithoutAck(200)).thenReturn(empty,batch);doAnswer(i->{client.stop();return null;}).when(second).ack(42);
   client.run();Thread worker=(Thread)ReflectionTestUtils.getField(client,"worker");worker.join(3000);assertFalse(worker.isAlive());
   verify(first).disconnect();verify(second).connect();verify(second).rollback();verify(second).ack(42);verify(second,never()).ack(-1);
   verify(second).subscribe("yudada\\.(question|app)");
   assertEquals(1L,client.status().get("failureCount"));assertNotNull(client.status().get("lastSuccessfulBatchAt"));
 }
 @Test void binlogRetainsUpdateTime()throws Exception{Question q=CanalClient.fromColumns(Arrays.asList(CanalEntry.Column.newBuilder().setName("id").setValue("123").build(),CanalEntry.Column.newBuilder().setName("updateTime").setValue("2026-10-14 12:00:00").build()));assertNotNull(q.getUpdateTime());assertEquals(123L,q.getId());}
 @Test void indexContainsTextWithoutScoreOrResultConfiguration(){Question q=new Question();q.setId(1L);q.setIsDelete(0);q.setQuestionContent(JSONUtil.toJsonStr(Fixtures.questions()));String text=QuestionIndexService.convert(q).getContent();assertTrue(text.contains("第一题"));assertTrue(text.contains("选项一"));assertFalse(text.contains("score"));assertFalse(text.contains("result"));}
 @Test void malformedJsonNeverFallsBackToRawAnswers(){Question q=new Question();q.setQuestionContent("private score and result invalid JSON");assertThrows(Exception.class,()->QuestionIndexService.convert(q));}
 @Test void appBinlogEnqueuesTaskWithoutWritingQuestionIndex()throws Exception {
   CanalClient client=new CanalClient();SearchTaskQueue queue=mock(SearchTaskQueue.class);ElasticsearchRestTemplate es=mock(ElasticsearchRestTemplate.class);ReflectionTestUtils.setField(client,"searchTasks",queue);ReflectionTestUtils.setField(client,"esTemplate",es);
   CanalEntry.RowData row=CanalEntry.RowData.newBuilder().addBeforeColumns(CanalEntry.Column.newBuilder().setName("id").setValue("123")).build();
   CanalEntry.RowChange change=CanalEntry.RowChange.newBuilder().setEventType(CanalEntry.EventType.DELETE).addRowDatas(row).build();
   CanalEntry.Entry entry=CanalEntry.Entry.newBuilder().setEntryType(CanalEntry.EntryType.ROWDATA).setHeader(CanalEntry.Header.newBuilder().setSchemaName("yudada").setTableName("app")).setStoreValue(change.toByteString()).build();
   client.processEntry(Collections.singletonList(entry));verify(queue).touch(123L);verifyNoInteractions(es);
 }
}
