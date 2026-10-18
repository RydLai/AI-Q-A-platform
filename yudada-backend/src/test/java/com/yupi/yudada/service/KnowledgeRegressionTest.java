package com.yupi.yudada.service;

import com.yupi.yudada.controller.KnowledgeBaseController;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.manager.AiManager;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.*;
import com.yupi.yudada.model.entity.KnowledgeDocument;
import com.yupi.yudada.regression.Fixtures;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.store.embedding.*;
import dev.langchain4j.store.embedding.filter.Filter;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KnowledgeRegressionTest {
    static final String ID="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", OTHER="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    KnowledgeService service; KnowledgeGateway gateway; KnowledgeDocumentRepository documents;
    AiManager ai; AiRequestLimiter limiter; EmbeddingStore<TextSegment> store;
    Embedding vector=Embedding.from(new float[1024]);
    @BeforeEach void init() {
        service=new KnowledgeService();gateway=mock(KnowledgeGateway.class);documents=mock(KnowledgeDocumentRepository.class);
        ai=mock(AiManager.class);limiter=mock(AiRequestLimiter.class);store=mock(EmbeddingStore.class);
        ReflectionTestUtils.setField(service,"gateway",gateway);ReflectionTestUtils.setField(service,"documents",documents);
        ReflectionTestUtils.setField(service,"aiManager",ai);ReflectionTestUtils.setField(service,"limiter",limiter);
        ReflectionTestUtils.setField(service,"locks",new Fixtures.LocalLock());
        ReflectionTestUtils.setField(service,"reranker",new KnowledgeReranker());
        when(gateway.store()).thenReturn(store);when(gateway.embedQuestion(anyString())).thenReturn(vector);
        when(gateway.failure(anyString(),any())).thenAnswer(c->new BusinessException(50001,c.getArgument(0)));
        when(documents.owned(1L)).thenReturn(Collections.singletonList(document(ID,1L,"READY")));
    }
    KnowledgeDocument document(String id,long user,String status) {
        KnowledgeDocument d=new KnowledgeDocument();d.setId(id);d.setUserId(user);d.setStatus(status);d.setFileName("资料.txt");d.setCharacterCount(20);d.setChunkCount(1);return d;
    }
    AskRequest question(String... ids) {AskRequest r=new AskRequest();r.setQuestion("演示代码是什么？");r.setDocumentIds(Arrays.asList(ids));return r;}
    TextSegment segment(long owner,String id) {
        Metadata m=new Metadata();m.put("ownerUserId",String.valueOf(owner));m.put("documentId",id);m.put("chunkIndex",1);
        return TextSegment.from("代码 ZXQ-7149",m);
    }
    EmbeddingMatch<TextSegment> match(long user,String id) {return new EmbeddingMatch<>(0.99,"vector",vector,segment(user,id));}
    void results(EmbeddingMatch<TextSegment>... matches) {when(store.search(any())).thenReturn(new EmbeddingSearchResult<>(Arrays.asList(matches)));}
    @Test void missingDocumentsAndNoMatchesNeverAskModel() {
        when(documents.owned(1L)).thenReturn(Collections.emptyList());assertFalse(service.ask(question(),Fixtures.user(1)).isGrounded());
        verifyNoInteractions(gateway,ai,limiter);
        when(documents.owned(1L)).thenReturn(Collections.singletonList(document(ID,1L,"READY")));results();
        assertFalse(service.ask(question(),Fixtures.user(1)).isGrounded());verify(ai,never()).doSyncStableRequest(anyString(),anyString());
    }
    @Test void foreignSelectionIsRejectedBeforeAnyProviderCall() {
        assertThrows(BusinessException.class,()->service.ask(question(OTHER),Fixtures.user(1)));verifyNoInteractions(gateway,ai,limiter);
    }
    @Test void searchRequiresBothOwnerAndReadyDocumentAndRejectsBadProviderRows() {
        results(match(2,ID),match(1,OTHER));assertFalse(service.ask(question(),Fixtures.user(1)).isGrounded());verify(ai,never()).doSyncStableRequest(anyString(),anyString());
        ArgumentCaptor<EmbeddingSearchRequest> request=ArgumentCaptor.forClass(EmbeddingSearchRequest.class);verify(store).search(request.capture());
        Filter f=request.getValue().filter();
        assertTrue(f.test(segment(1,ID).metadata()));assertFalse(f.test(segment(2,ID).metadata()));assertFalse(f.test(segment(1,OTHER).metadata()));
    }
    @Test void validAnswerIncludesOnlyCitedTrustedSource() {
        results(match(1,ID));when(ai.doSyncStableRequest(anyString(),anyString())).thenReturn("{\"answer\":\"代码为 ZXQ-7149 [1]\",\"grounded\":true,\"citations\":[1]}");
        Answer answer=service.ask(question(ID),Fixtures.user(1));assertTrue(answer.isGrounded());assertEquals(1,answer.getSources().size());assertEquals(ID,answer.getSources().get(0).getDocumentId());
    }
    @Test void forgedOrUnlistedCitationIsRejected() {
        Source s=new Source();s.setNumber(1);
        assertThrows(BusinessException.class,()->service.groundedAnswer("q","{\"answer\":\"假出处[2]\",\"grounded\":true,\"citations\":[2]}",Arrays.asList(s)));
        assertThrows(BusinessException.class,()->service.groundedAnswer("q","{\"answer\":\"出处[1]和[2]\",\"grounded\":true,\"citations\":[1]}",Arrays.asList(s)));
        assertThrows(BusinessException.class,()->service.groundedAnswer("q","{\"answer\":\"无引用\",\"grounded\":true,\"citations\":[]}",Arrays.asList(s)));
    }
    @Test void insufficientEvidenceNeverReturnsInventedModelText() {
        Answer a=service.groundedAnswer("q","{\"answer\":\"编造内容\",\"grounded\":false,\"citations\":[]}",Collections.emptyList());
        assertFalse(a.isGrounded());assertEquals(KnowledgeService.NO_EVIDENCE,a.getAnswer());assertTrue(a.getSources().isEmpty());
    }
    @Test void malformedModelCitationReturnsSafeBusinessError() {
        Source source=new Source();source.setNumber(1);
        assertThrows(BusinessException.class,()->service.groundedAnswer("q","{\"answer\":\"错误[1]\",\"grounded\":true,\"citations\":[\"invalid\"]}",Arrays.asList(source)));
    }
    MockMultipartFile file(String text) {return new MockMultipartFile("file","资料.txt","text/plain",text.getBytes(StandardCharsets.UTF_8));}
    @Test void duplicateUploadDoesNotSpendProviderQuota() {
        when(documents.readyByDigest(eq(1L),anyString())).thenReturn(document(ID,1L,"READY"));
        assertEquals(ID,service.upload(file("hello"),Fixtures.user(1)).getId());verifyNoInteractions(gateway,limiter,store);
    }
    @Test void uploadBatchesAtMostTenAndMarksReadyOnlyAfterAllWrites() {
        when(documents.save(any(KnowledgeDocument.class))).thenReturn(true);when(documents.state(anyString(),anyString(),anyInt(),anyInt(),any())).thenReturn(true);
        when(gateway.embedDocuments(anyList())).thenAnswer(c->{List<TextSegment> batch=c.getArgument(0);assertTrue(batch.size()<=10);return Collections.nCopies(batch.size(),vector);});
        StringBuilder text=new StringBuilder();for(int i=0;i<2000;i++)text.append("第").append(i).append("项是知识库验收内容。\n");
        DocumentView uploaded=service.upload(file(text.toString()),Fixtures.user(1));assertEquals("READY",uploaded.getStatus());assertTrue(uploaded.getChunkCount()>10);
        verify(gateway,atLeast(2)).embedDocuments(anyList());verify(documents).state(eq(uploaded.getId()),eq("READY"),anyInt(),eq(uploaded.getChunkCount()),isNull());
    }
    @Test void partialWriteFailureCleansVectorsAndStaysFailed() {
        when(documents.save(any(KnowledgeDocument.class))).thenReturn(true);when(gateway.embedDocuments(anyList())).thenReturn(Arrays.asList(vector));
        when(store.addAll(anyList(),anyList())).thenThrow(new IllegalStateException("partial write"));
        assertThrows(BusinessException.class,()->service.upload(file("可用于入库验收的文档内容。"),Fixtures.user(1)));
        ArgumentCaptor<Filter> f=ArgumentCaptor.forClass(Filter.class);verify(store).removeAll(f.capture());
        verify(documents).state(anyString(),eq("FAILED"),anyInt(),eq(0),anyString());verify(documents,never()).state(anyString(),eq("READY"),anyInt(),anyInt(),any());
        assertFalse(f.getValue().test(segment(2,ID).metadata()));
    }
    @Test void deleteForeignDocumentNeverTouchesVectorStore() {
        when(documents.getById(ID)).thenReturn(document(ID,2L,"READY"));assertThrows(BusinessException.class,()->service.delete(ID,Fixtures.user(1)));verifyNoInteractions(gateway,store);
    }
    @Test void deleteFiltersByOwnerAndDocumentBeforeRemovingCatalog() {
        when(documents.getById(ID)).thenReturn(document(ID,1L,"READY"));when(documents.state(eq(ID),eq("DELETING"),anyInt(),anyInt(),isNull())).thenReturn(true);when(documents.removeById(ID)).thenReturn(true);
        assertTrue(service.delete(ID,Fixtures.user(1)));ArgumentCaptor<Filter> f=ArgumentCaptor.forClass(Filter.class);verify(store).removeAll(f.capture());
        assertTrue(f.getValue().test(segment(1,ID).metadata()));assertFalse(f.getValue().test(segment(2,ID).metadata()));assertFalse(f.getValue().test(segment(1,OTHER).metadata()));verify(documents).removeById(ID);
    }
    @Test void everyControllerOperationRequiresLogin() {
        KnowledgeBaseController controller=new KnowledgeBaseController();UserService users=mock(UserService.class);ReflectionTestUtils.setField(controller,"users",users);ReflectionTestUtils.setField(controller,"knowledge",service);
        MockHttpServletRequest request=new MockHttpServletRequest();when(users.getLoginUser(request)).thenThrow(new BusinessException(40100,"登录"));
        assertThrows(BusinessException.class,()->controller.add(file("a"),request));assertThrows(BusinessException.class,()->controller.ask(question(),request));assertThrows(BusinessException.class,()->controller.documents(request));
        assertThrows(BusinessException.class,()->controller.delete(new DeleteRequest(),request));assertThrows(BusinessException.class,()->controller.status(request));assertThrows(BusinessException.class,()->controller.check(request));verifyNoInteractions(gateway,documents,ai);
        assertThrows(BusinessException.class,()->controller.questions(new QuestionsRequest(),request));
    }
    @Test void queryEmbeddingUsesQueryTaskType() {
        KnowledgeGateway real=new KnowledgeGateway();ObjectProvider<EmbeddingModel> provider=mock(ObjectProvider.class);EmbeddingModel model=mock(EmbeddingModel.class);
        ReflectionTestUtils.setField(real,"enabled",true);ReflectionTestUtils.setField(real,"key","test");ReflectionTestUtils.setField(real,"uri","test");ReflectionTestUtils.setField(real,"token","test");ReflectionTestUtils.setField(real,"embeddings",provider);
        when(provider.getObject()).thenReturn(model);when(model.embedAll(anyList())).thenReturn(Response.from(Arrays.asList(vector)));
        real.embedQuestion("question");ArgumentCaptor<List> input=ArgumentCaptor.forClass(List.class);verify(model).embedAll(input.capture());
        assertEquals("query",((TextSegment)input.getValue().get(0)).metadata().getString("type"));
    }
}
