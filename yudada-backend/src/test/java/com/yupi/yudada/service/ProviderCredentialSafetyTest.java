package com.yupi.yudada.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yudada.exception.BusinessException;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/** In-memory mocks only: never loads local credentials or contacts providers. */
class ProviderCredentialSafetyTest {
    private static final String FAKE_KEY = "sk-unit-test-not-a-real-credential";

    @Test void rerankErrorsDiscardUpstreamCredentialsAndExceptionCause() {
        QwenRerankClient client = new QwenRerankClient();
        ReflectionTestUtils.setField(client, "key", FAKE_KEY);
        MockRestServiceServer server = MockRestServiceServer.createServer(
                (RestTemplate) ReflectionTestUtils.getField(client, "rest"));
        for (HttpStatus status : Arrays.asList(HttpStatus.UNAUTHORIZED, HttpStatus.TOO_MANY_REQUESTS,
                HttpStatus.INTERNAL_SERVER_ERROR)) {
            server.expect(requestTo("https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank"))
                    .andRespond(withStatus(status).body("Upstream accidentally echoed Authorization: Bearer " + FAKE_KEY));
        }
        for (int i = 0; i < 3; i++) {
            BusinessException error = assertThrows(BusinessException.class,
                    () -> client.rerank("synthetic query", Arrays.asList("document one", "document two")));
            assertFalse(error.getMessage().contains(FAKE_KEY));
            assertNull(error.getCause());
        }
        server.verify();
    }

    @Test void embeddingErrorsDoNotExposeCredentialsInResponseOrLog() {
        KnowledgeGateway gateway = configuredGateway();
        ObjectProvider<EmbeddingModel> provider = mock(ObjectProvider.class);
        EmbeddingModel model = mock(EmbeddingModel.class);
        ReflectionTestUtils.setField(gateway, "embeddings", provider);
        when(provider.getObject()).thenReturn(model);
        when(model.embedAll(anyList())).thenThrow(new IllegalStateException("invalid_api_key " + FAKE_KEY));
        Logger logger = (Logger) LoggerFactory.getLogger(KnowledgeGateway.class);
        ListAppender<ILoggingEvent> captured = new ListAppender<>();
        captured.start();
        logger.addAppender(captured);
        try {
            BusinessException error = assertThrows(BusinessException.class, () -> gateway.embedQuestion("synthetic query"));
            assertFalse(error.getMessage().contains(FAKE_KEY));
            assertNull(error.getCause());
            assertFalse(captured.list.isEmpty());
            for (ILoggingEvent event : captured.list) {
                assertFalse(event.getFormattedMessage().contains(FAKE_KEY));
                assertNull(event.getThrowableProxy());
            }
        } finally {
            logger.detachAppender(captured);
            captured.stop();
        }
    }

    @Test void knowledgeStatusOnlyReportsConfigurationState() throws Exception {
        String json = new ObjectMapper().writeValueAsString(configuredGateway().status());
        assertFalse(json.contains(FAKE_KEY));
        assertFalse(json.contains("milvus-test-token"));
        assertFalse(json.contains("api-key"));
    }

    private KnowledgeGateway configuredGateway() {
        KnowledgeGateway gateway = new KnowledgeGateway();
        ReflectionTestUtils.setField(gateway, "enabled", true);
        ReflectionTestUtils.setField(gateway, "key", FAKE_KEY);
        ReflectionTestUtils.setField(gateway, "uri", "https://milvus.invalid");
        ReflectionTestUtils.setField(gateway, "token", "milvus-test-token");
        return gateway;
    }
}
