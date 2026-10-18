package com.yupi.yudada.service;
import com.yupi.yudada.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Intercepts all HTTP in memory; never reads real credentials. */
class HotspotPaidClientTest {
    HotspotPaidClient client;MockRestServiceServer server;
    @BeforeEach void setup(){client=new HotspotPaidClient();ReflectionTestUtils.setField(client,"key","synthetic-test-key");ReflectionTestUtils.setField(client,"codec",new HotspotContent());server=MockRestServiceServer.createServer((RestTemplate)ReflectionTestUtils.getField(client,"rest"));}
    @Test void searchRetainsBillingStatusEvenIfUnsafeResultsAreFiltered(){
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search")).andExpect(header("Authorization","Bearer synthetic-test-key")).andExpect(jsonPath("$.need_content").value(false))
                .andRespond(withSuccess("{\"results\":[{\"url\":\"http://localhost/\",\"title\":\"unsafe\"}]}",MediaType.APPLICATION_JSON));
        HotspotPaidClient.SearchResult outcome=client.search("test");assertTrue(outcome.isBillable());assertTrue(outcome.getResults().isEmpty());server.verify();
    }
    @Test void emptySearchIsNotEstimatedAsBillableAndFetchUsesOfficialEndpoint(){
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search")).andRespond(withSuccess("{\"results\":[]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.deepseek.com/v1/tools/fetch")).andExpect(jsonPath("$.url").value("https://example.org/doc"))
                .andRespond(withSuccess("{\"title\":\"source\",\"content\":\"synthetic text\"}",MediaType.APPLICATION_JSON));
        assertFalse(client.search("test").isBillable());assertEquals("synthetic text",client.fetch("https://example.org/doc").get("text"));server.verify();
    }
    @Test void upstreamErrorsNeverExposeCredentialsOrResponseBody(){
        server.expect(requestTo("https://api.deepseek.com/v1/tools/search")).andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("synthetic-test-key PRIVATE_BODY"));
        BusinessException error=assertThrows(BusinessException.class,()->client.search("test"));assertFalse(error.getMessage().contains("synthetic-test-key"));assertFalse(error.getMessage().contains("PRIVATE_BODY"));assertNull(error.getCause());server.verify();
    }
}
