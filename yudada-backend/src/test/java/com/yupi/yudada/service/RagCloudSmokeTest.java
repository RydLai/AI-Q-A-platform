package com.yupi.yudada.service;

import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.dashscope.*;
import dev.langchain4j.store.embedding.*;
import dev.langchain4j.store.embedding.milvus.MilvusEmbeddingStore;
import io.milvus.param.*;
import io.milvus.common.clientenum.ConsistencyLevelEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static dev.langchain4j.store.embedding.filter.MetadataFilterBuilder.metadataKey;

/** Opt-in small real-provider check. Never reads or deletes another document. */
@EnabledIfEnvironmentVariable(named="RUN_RAG_SMOKE",matches="true")
@EnabledIfEnvironmentVariable(named="RUN_DEEPSEEK_SMOKE",matches="true")
class RagCloudSmokeTest {
    @Test void realProvidersSupportUploadGroundedAnswerAndRemoval() throws Exception {
        String owner="smoke-"+UUID.randomUUID();
        QwenEmbeddingModel model=QwenEmbeddingModel.builder().apiKey(System.getenv("QWEN_API_KEY")).modelName("text-embedding-v3").build();
        EmbeddingStore<TextSegment> store=MilvusEmbeddingStore.builder().uri(System.getenv("MILVUS_URI")).token(System.getenv("MILVUS_TOKEN"))
                .collectionName("ai_quiz_rag_v1").dimension(1024).indexType(IndexType.AUTOINDEX).metricType(MetricType.COSINE).consistencyLevel(ConsistencyLevelEnum.STRONG).build();
        KnowledgeGateway gateway=new KnowledgeGateway();
        org.springframework.beans.factory.ObjectProvider<dev.langchain4j.model.embedding.EmbeddingModel> ep=mock(org.springframework.beans.factory.ObjectProvider.class);
        org.springframework.beans.factory.ObjectProvider<EmbeddingStore<TextSegment>> sp=mock(org.springframework.beans.factory.ObjectProvider.class);
        when(ep.getObject()).thenReturn(model);when(sp.getObject()).thenReturn(store);
        org.springframework.test.util.ReflectionTestUtils.setField(gateway,"embeddings",ep);org.springframework.test.util.ReflectionTestUtils.setField(gateway,"stores",sp);
        org.springframework.test.util.ReflectionTestUtils.setField(gateway,"enabled",true);org.springframework.test.util.ReflectionTestUtils.setField(gateway,"key",System.getenv("QWEN_API_KEY"));
        org.springframework.test.util.ReflectionTestUtils.setField(gateway,"uri",System.getenv("MILVUS_URI"));org.springframework.test.util.ReflectionTestUtils.setField(gateway,"token",System.getenv("MILVUS_TOKEN"));
        com.yupi.yudada.config.AIConfig config=new com.yupi.yudada.config.AIConfig();
        DeepSeekClient chat=new DeepSeekClient();org.springframework.test.util.ReflectionTestUtils.setField(chat,"key",System.getenv("DEEPSEEK_API_KEY"));org.springframework.test.util.ReflectionTestUtils.setField(config,"client",chat);
        com.yupi.yudada.manager.AiManager ai=new com.yupi.yudada.manager.AiManager();org.springframework.test.util.ReflectionTestUtils.setField(ai,"aiConfig",config);
        KnowledgeService service=new KnowledgeService();KnowledgeDocumentRepository repo=mock(KnowledgeDocumentRepository.class);
        java.util.Map<String,com.yupi.yudada.model.entity.KnowledgeDocument> rows=new java.util.HashMap<>();
        // Random negative user ID isolates this opt-in test from real users.
        long userId=-Math.abs(UUID.randomUUID().getMostSignificantBits());
        when(repo.owned(userId)).thenAnswer(c->new ArrayList<>(rows.values()));
        when(repo.save(any(com.yupi.yudada.model.entity.KnowledgeDocument.class))).thenAnswer(c->{com.yupi.yudada.model.entity.KnowledgeDocument d=c.getArgument(0);rows.put(d.getId(),d);return true;});
        when(repo.state(anyString(),anyString(),anyInt(),anyInt(),any())).thenAnswer(c->{rows.get(c.<String>getArgument(0)).setStatus(c.getArgument(1));return true;});
        when(repo.getById(anyString())).thenAnswer(c->rows.get(c.<String>getArgument(0)));when(repo.removeById(anyString())).thenAnswer(c->rows.remove(c.<String>getArgument(0))!=null);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"gateway",gateway);org.springframework.test.util.ReflectionTestUtils.setField(service,"documents",repo);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"aiManager",ai);org.springframework.test.util.ReflectionTestUtils.setField(service,"limiter",mock(AiRequestLimiter.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"locks",new com.yupi.yudada.regression.Fixtures.LocalLock());
        org.springframework.test.util.ReflectionTestUtils.setField(service,"reranker",new KnowledgeReranker());
        com.yupi.yudada.model.entity.User user=com.yupi.yudada.regression.Fixtures.user(userId);
        try {
            String fact="星桥项目知识库验收资料。项目内部演示代码是 ZXQ-7149。项目负责人是林桐。资料仅用于测试。";
            com.yupi.yudada.model.dto.knowledge.KnowledgeModels.DocumentView d=service.upload(new org.springframework.mock.web.MockMultipartFile("file","rag-smoke.txt","text/plain",fact.getBytes(java.nio.charset.StandardCharsets.UTF_8)),user);
            assertEquals("READY",d.getStatus());
            com.yupi.yudada.model.dto.knowledge.KnowledgeModels.AskRequest request=new com.yupi.yudada.model.dto.knowledge.KnowledgeModels.AskRequest();
            request.setQuestion("星桥项目的内部演示代码是什么？");request.setDocumentIds(Arrays.asList(d.getId()));
            com.yupi.yudada.model.dto.knowledge.KnowledgeModels.Answer answer=service.ask(request,user);
            assertTrue(answer.isGrounded());assertTrue(answer.getAnswer().contains("ZXQ-7149"));assertFalse(answer.getSources().isEmpty());
            DeepSeekClient structured=new DeepSeekClient();org.springframework.test.util.ReflectionTestUtils.setField(structured,"key",System.getenv("DEEPSEEK_API_KEY"));
            KnowledgeQuestionGenerator generator=new KnowledgeQuestionGenerator();org.springframework.test.util.ReflectionTestUtils.setField(generator,"client",structured);
            org.springframework.test.util.ReflectionTestUtils.setField(generator,"validator",new QuestionJsonValidator());org.springframework.test.util.ReflectionTestUtils.setField(service,"questionGenerator",generator);
            com.yupi.yudada.controller.KnowledgeBaseController controller=new com.yupi.yudada.controller.KnowledgeBaseController();
            UserService users=mock(UserService.class);when(users.getLoginUser(any())).thenReturn(user);
            org.springframework.test.util.ReflectionTestUtils.setField(controller,"users",users);org.springframework.test.util.ReflectionTestUtils.setField(controller,"knowledge",service);
            org.springframework.test.web.servlet.MockMvc mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
            String body="{\"question\":\"项目内部演示代码\",\"count\":1,\"documentIds\":[\""+d.getId()+"\"]}";
            String response=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/knowledge/questions")
                    .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getContentAsString();
            com.fasterxml.jackson.databind.JsonNode data=new com.fasterxml.jackson.databind.ObjectMapper().readTree(response);
            assertEquals(0,data.path("code").asInt());assertTrue(data.path("data").path("grounded").asBoolean());
            assertEquals(1,data.path("data").path("questions").size());assertTrue(response.contains("ZXQ-7149"));
            assertTrue(service.delete(d.getId(),user));assertTrue(rows.isEmpty());
        } finally {store.removeAll(metadataKey("ownerUserId").isEqualTo(String.valueOf(userId)));}
    }
    @Test void actualSdkCanEmbedStoreSearchIsolateAndDelete() {
        String owner="smoke-"+UUID.randomUUID(),id=UUID.randomUUID().toString().replace("-","");
        QwenEmbeddingModel model=QwenEmbeddingModel.builder().apiKey(System.getenv("QWEN_API_KEY")).modelName("text-embedding-v3").build();
        EmbeddingStore<TextSegment> store=MilvusEmbeddingStore.builder().uri(System.getenv("MILVUS_URI")).token(System.getenv("MILVUS_TOKEN"))
                .collectionName("ai_quiz_rag_v1").dimension(1024).indexType(IndexType.AUTOINDEX).metricType(MetricType.COSINE).consistencyLevel(ConsistencyLevelEnum.STRONG).build();
        Metadata m=new Metadata();m.put("ownerUserId",owner);m.put("documentId",id);m.put("chunkIndex",1);
        TextSegment doc=TextSegment.from("知识库连接验收：演示代码为 ZXQ-7149。",m);
        dev.langchain4j.store.embedding.filter.Filter f=metadataKey("ownerUserId").isEqualTo(owner).and(metadataKey("documentId").isEqualTo(id));
        try {
            Embedding embedding=model.embed(doc).content();assertEquals(1024,embedding.dimension());store.addAll(Arrays.asList(embedding),Arrays.asList(doc));
            Embedding query=model.embedAll(Arrays.asList(TextSegment.from("演示代码是什么？",Metadata.from("type","query")))).content().get(0);
            assertFalse(store.search(EmbeddingSearchRequest.builder().queryEmbedding(query).maxResults(3).filter(f).build()).matches().isEmpty());
            assertTrue(store.search(EmbeddingSearchRequest.builder().queryEmbedding(query).maxResults(3).filter(metadataKey("ownerUserId").isEqualTo(owner+"-foreign")).build()).matches().isEmpty());
            DeepSeekClient chat=new DeepSeekClient();org.springframework.test.util.ReflectionTestUtils.setField(chat,"key",System.getenv("DEEPSEEK_API_KEY"));
            assertFalse(chat.chat(Arrays.asList(dev.langchain4j.data.message.UserMessage.from("仅回复 OK")),0).content().text().trim().isEmpty());
        } finally {store.removeAll(f);}
    }
}
