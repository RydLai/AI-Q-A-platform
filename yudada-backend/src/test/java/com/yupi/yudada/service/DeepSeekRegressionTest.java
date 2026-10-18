package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yudada.config.AIConfig;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.manager.AiManager;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.output.Response;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** All requests are intercepted in memory. No provider API is called. */
class DeepSeekRegressionTest {
    DeepSeekClient client;MockRestServiceServer server;
    @BeforeEach void init(){client=new DeepSeekClient();ReflectionTestUtils.setField(client,"key","deepseek-unit-only");server=MockRestServiceServer.createServer((RestTemplate)ReflectionTestUtils.getField(client,"rest"));}
    List<ChatMessage> messages(){return Arrays.asList(SystemMessage.from("仅依据资料返回 JSON"),UserMessage.from("synthetic document"));}
    String completed(String text)throws Exception {
        return "{\"status\":\"completed\",\"error\":null,\"incomplete_details\":null,\"output\":[{\"type\":\"reasoning\",\"content\":[]},{\"type\":\"message\",\"role\":\"assistant\",\"status\":\"completed\",\"content\":[{\"type\":\"output_text\",\"text\":"+new ObjectMapper().writeValueAsString(text)+"}]}]}";
    }
    @Test void chatPreservesRolesUsesFlashAndDisablesThinking() {
        server.expect(requestTo("https://api.deepseek.com/chat/completions")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization","Bearer deepseek-unit-only"))
                .andExpect(jsonPath("$.model").value("deepseek-flash"))
                .andExpect(jsonPath("$.thinking.type").value("disabled"))
                .andExpect(jsonPath("$.temperature").value(0.05))
                .andExpect(jsonPath("$.max_tokens").value(6000))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].content").value("synthetic document"))
                .andExpect(jsonPath("$.enable_thinking").doesNotExist()).andExpect(jsonPath("$.top_p").doesNotExist())
                .andRespond(withSuccess("{\"model\":\"reported-flash-version\",\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"OK\",\"reasoning_content\":\"private reasoning\"}}],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":2}}",MediaType.APPLICATION_JSON));
        Response<AiMessage> response=client.chat(messages(),0.05);assertEquals("OK",response.content().text());assertEquals(12,response.tokenUsage().totalTokenCount());assertEquals("reported-flash-version",response.metadata().get("model"));server.verify();
    }
    @Test void aiServicesUsesTheDeepSeekAdapterWithoutConversationLeak() {
        for(String source:Arrays.asList("DOCUMENT_ONE","DOCUMENT_TWO"))server.expect(requestTo("https://api.deepseek.com/chat/completions"))
                .andExpect(jsonPath("$.messages[1].content").value(source))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"[]\"}}]}",MediaType.APPLICATION_JSON));
        AIConfig config=new AIConfig();ReflectionTestUtils.setField(config,"client",client);
        AiExamGenerator generator=config.aiExamGenerator(config.chatLanguageModel());
        assertEquals("[]",generator.generateQuestions("DOCUMENT_ONE"));assertEquals("[]",generator.generateQuestions("DOCUMENT_TWO"));server.verify();
    }
    @Test void structuredGenerationUsesResponsesSchemaWithoutQwenParameters()throws Exception {
        server.expect(requestTo("https://api.deepseek.com/responses")).andExpect(header("Authorization","Bearer deepseek-unit-only"))
                .andExpect(jsonPath("$.model").value("deepseek-flash"))
                .andExpect(jsonPath("$.reasoning.effort").value("none"))
                .andExpect(jsonPath("$.max_output_tokens").value(6000))
                .andExpect(jsonPath("$.text.format.type").value("json_schema"))
                .andExpect(jsonPath("$.text.format.name").value("grounded_questions"))
                .andExpect(jsonPath("$.text.format.schema.additionalProperties").value(false))
                .andExpect(jsonPath("$.instructions").value("JSON instructions"))
                .andExpect(jsonPath("$.input").value("input"))
                .andExpect(jsonPath("$.response_format").doesNotExist()).andExpect(jsonPath("$.enable_thinking").doesNotExist())
                .andRespond(withSuccess(completed("{\"grounded\":false,\"questions\":[]}"),MediaType.APPLICATION_JSON));
        String raw=client.generate("JSON instructions","input",0,new KnowledgeQuestionGenerator().schema());
        assertFalse(new QuestionJsonValidator().parse(raw,Collections.emptyList(),1).isGrounded());server.verify();
    }
    @Test void refusesEmptyRefusedFailedAndIncompleteResponses()throws Exception {
        List<String> bodies=Arrays.asList(completed(""),"{\"status\":\"failed\",\"output\":[]}",
                "{\"status\":\"incomplete\",\"incomplete_details\":{\"reason\":\"max_output_tokens\"},\"output\":[]}",
                "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"refusal\",\"refusal\":\"no\"}]}]}");
        for(String body:bodies)server.expect(requestTo("https://api.deepseek.com/responses")).andRespond(withSuccess(body,MediaType.APPLICATION_JSON));
        for(String ignored:bodies)assertThrows(BusinessException.class,()->client.generate("JSON","input",0,new KnowledgeQuestionGenerator().schema()));server.verify();
    }
    @Test void chatRejectsTruncationAndEmptyContentWithoutAutomaticRetry() {
        for(String body:Arrays.asList("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"partial\"}}]}","{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\" \"}}]}"))
            server.expect(requestTo("https://api.deepseek.com/chat/completions")).andRespond(withSuccess(body,MediaType.APPLICATION_JSON));
        assertThrows(BusinessException.class,()->client.chat(messages(),0));assertThrows(BusinessException.class,()->client.chat(messages(),0));server.verify();
    }
    @Test void missingKeyAndInvalidSamplingNeverSendRequests() {
        assertThrows(BusinessException.class,()->client.chat(messages(),Double.NaN));assertThrows(BusinessException.class,()->client.chat(messages(),-1));
        ReflectionTestUtils.setField(client,"key","");assertThrows(BusinessException.class,()->client.chat(messages(),0));server.verify();
    }
    @Test void providerErrorsDoNotExposeUpstreamBodiesOrCredentials() {
        for(HttpStatus status:Arrays.asList(HttpStatus.UNAUTHORIZED,HttpStatus.PAYMENT_REQUIRED,HttpStatus.TOO_MANY_REQUESTS,HttpStatus.INTERNAL_SERVER_ERROR))
            server.expect(requestTo("https://api.deepseek.com/chat/completions")).andRespond(withStatus(status).body("SECRET_KEY_AND_DOCUMENT"));
        for(int i=0;i<4;i++){BusinessException error=assertThrows(BusinessException.class,()->client.chat(messages(),0));assertFalse(error.getMessage().contains("SECRET"));assertNull(error.getCause());}server.verify();
    }
    @Test void aiManagerKeepsActionableConfigurationErrors() {
        AIConfig config=new AIConfig();ReflectionTestUtils.setField(config,"client",client);ReflectionTestUtils.setField(client,"key","");
        AiManager manager=new AiManager();ReflectionTestUtils.setField(manager,"aiConfig",config);
        assertTrue(assertThrows(BusinessException.class,()->manager.doSyncStableRequest("s","u")).getMessage().contains("DEEPSEEK_API_KEY"));server.verify();
    }
    @Test void qwenRerankRetainsIndependentKeyAndResponseProtocol() {
        QwenRerankClient rerank=new QwenRerankClient();ReflectionTestUtils.setField(rerank,"key","qwen-unit-only");MockRestServiceServer qwen=MockRestServiceServer.createServer((RestTemplate)ReflectionTestUtils.getField(rerank,"rest"));
        qwen.expect(requestTo("https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank"))
                .andExpect(header("Authorization","Bearer qwen-unit-only")).andExpect(jsonPath("$.model").value("qwen3-rerank"))
                .andExpect(jsonPath("$.input.documents[1]").value("doc2"))
                .andRespond(withSuccess("{\"output\":{\"results\":[{\"index\":1,\"relevance_score\":0.9},{\"index\":0,\"relevance_score\":0.3}]}}",MediaType.APPLICATION_JSON));
        assertEquals(Arrays.asList(1,0),rerank.rerank("q",Arrays.asList("doc1","doc2")));qwen.verify();server.verify();
    }
    @Test void missingChatKeyPreventsPaidRetrieval() {
        KnowledgeService service=new KnowledgeService();KnowledgeDocumentRepository documents=mock(KnowledgeDocumentRepository.class);KnowledgeGateway gateway=mock(KnowledgeGateway.class);AiManager manager=mock(AiManager.class);
        ReflectionTestUtils.setField(service,"documents",documents);ReflectionTestUtils.setField(service,"gateway",gateway);ReflectionTestUtils.setField(service,"aiManager",manager);ReflectionTestUtils.setField(service,"locks",new com.yupi.yudada.regression.Fixtures.LocalLock());
        com.yupi.yudada.model.entity.KnowledgeDocument document=new com.yupi.yudada.model.entity.KnowledgeDocument();document.setId("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");document.setStatus("READY");
        when(documents.owned(1L)).thenReturn(Collections.singletonList(document));doThrow(new BusinessException(50001,"DEEPSEEK_API_KEY missing")).when(manager).requireConfigured();
        com.yupi.yudada.model.dto.knowledge.KnowledgeModels.AskRequest request=new com.yupi.yudada.model.dto.knowledge.KnowledgeModels.AskRequest();request.setQuestion("question");
        assertThrows(BusinessException.class,()->service.ask(request,com.yupi.yudada.regression.Fixtures.user(1)));verifyNoInteractions(gateway);
    }
    @Test void springWiringUsesIndependentChatAndRerankConfigurationWithoutStartupRequests() {
        try(org.springframework.context.annotation.AnnotationConfigApplicationContext context=new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            org.springframework.test.context.support.TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                    "ai.chat.api-key=deepseek-spring-unit","ai.chat.model=deepseek-flash","ai.chat.base-url=http://127.0.0.1:1","knowledge.qwen.api-key=qwen-spring-unit");
            context.register(AIConfig.class,DeepSeekClient.class,QwenRerankClient.class,AiManager.class);context.refresh();
            DeepSeekClient wired=context.getBean(DeepSeekClient.class);assertTrue(wired.configured());
            assertEquals("qwen-spring-unit",ReflectionTestUtils.getField(context.getBean(QwenRerankClient.class),"key"));
            MockRestServiceServer local=MockRestServiceServer.createServer((RestTemplate)ReflectionTestUtils.getField(wired,"rest"));
            local.expect(requestTo("http://127.0.0.1:1/chat/completions")).andExpect(header("Authorization","Bearer deepseek-spring-unit"))
                    .andExpect(jsonPath("$.model").value("deepseek-flash"))
                    .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"OK\"}}]}",MediaType.APPLICATION_JSON));
            assertEquals("OK",context.getBean(AiManager.class).doSyncStableRequest("s","u"));local.verify();
        }
    }
}
