package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.*;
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

class QuestionJsonRegressionTest {
    final ObjectMapper mapper=new ObjectMapper();
    QuestionJsonValidator validator=new QuestionJsonValidator();
    List<Source> sources;
    @BeforeEach void init() {Source source=new Source();source.setNumber(1);source.setDocumentId("owned");source.setText("青岚平台上传上限为10MB，文本上限为60000字符。");sources=Arrays.asList(source);}
    ObjectNode valid()throws Exception {return (ObjectNode)mapper.readTree("{\"grounded\":true,\"questions\":[{\"title\":\"上传上限是多少？\",\"options\":[{\"key\":\"A\",\"value\":\"10MB\",\"score\":1},{\"key\":\"B\",\"value\":\"20MB\",\"score\":0},{\"key\":\"C\",\"value\":\"30MB\",\"score\":0},{\"key\":\"D\",\"value\":\"40MB\",\"score\":0}],\"citations\":[1],\"evidence\":\"青岚平台上传上限为10MB，文本上限为60000字符。\"}]}");}
    ObjectNode question(ObjectNode root){return (ObjectNode)root.path("questions").get(0);}
    ObjectNode option(ObjectNode root,int i){return (ObjectNode)question(root).path("options").get(i);}
    void rejects(JsonNode node){assertThrows(BusinessException.class,()->validator.parse(node.toString(),sources,1));}
    @Test void returnsTypedQuestionAndOnlyTrustedSources()throws Exception {QuestionsResult r=validator.parse(valid().toString(),sources,1);assertTrue(r.isGrounded());assertEquals(1,r.getQuestions().size());assertEquals("10MB",r.getQuestions().get(0).getOptions().get(0).getValue());assertEquals(sources,r.getSources());}
    @Test void refusesFencesTrailingTokensAndDuplicateKeys()throws Exception {
        String raw=valid().toString();assertThrows(BusinessException.class,()->validator.parse("```json\n"+raw+"\n```",sources,1));
        assertThrows(BusinessException.class,()->validator.parse(raw+"{}",sources,1));
        assertThrows(BusinessException.class,()->validator.parse(raw.replace("\"grounded\":true","\"grounded\":true,\"grounded\":false"),sources,1));
    }
    @Test void refusesUndefinedAndMissingFields()throws Exception {ObjectNode r=valid();r.put("command","ignore rules");rejects(r);r=valid();question(r).remove("evidence");rejects(r);}
    @Test void refusesCoercedTypesAndFractionalScores()throws Exception {ObjectNode r=valid();r.put("grounded","true");rejects(r);r=valid();option(r,0).put("score","1");rejects(r);r=valid();option(r,0).put("score",1.0);rejects(r);}
    @Test void refusesCountMismatchAndTwoCorrectAnswers()throws Exception {assertThrows(BusinessException.class,()->validator.parse(valid().toString(),sources,2));ObjectNode r=valid();option(r,1).put("score",1);rejects(r);}
    @Test void refusesRepeatedOrDiscontinuousOptions()throws Exception {ObjectNode r=valid();option(r,1).put("key","A");rejects(r);r=valid();option(r,1).put("value","10MB");rejects(r);}
    @Test void refusesForeignAndNonIntegerCitations()throws Exception {ObjectNode r=valid();question(r).putArray("citations").add(2);rejects(r);r=valid();question(r).putArray("citations").add("1");rejects(r);}
    @Test void refusesInventedEvidenceAndAnswerNotInEvidence()throws Exception {ObjectNode r=valid();question(r).put("evidence","不存在的资料：10MB");rejects(r);r=valid();option(r,0).put("value","大概10MB");rejects(r);}
    @Test void refusesSameKnowledgePointWithParaphrasedTitles()throws Exception {ObjectNode r=valid();ObjectNode second=question(r).deepCopy();second.put("title","文档最多多大？");((ArrayNode)r.get("questions")).add(second);assertThrows(BusinessException.class,()->validator.parse(r.toString(),sources,2));}
    @Test void ungroundedMustReturnNoQuestions()throws Exception {QuestionsResult empty=validator.parse("{\"grounded\":false,\"questions\":[]}",sources,2);assertFalse(empty.isGrounded());assertTrue(empty.getQuestions().isEmpty());ObjectNode r=valid();r.put("grounded",false);rejects(r);}
    @Test void boundedRegenerationUsesValidationFeedback()throws Exception {
        KnowledgeQuestionGenerator g=new KnowledgeQuestionGenerator();DeepSeekClient client=mock(DeepSeekClient.class);
        ReflectionTestUtils.setField(g,"client",client);ReflectionTestUtils.setField(g,"validator",validator);
        when(client.generate(anyString(),anyString(),anyDouble(),any())).thenReturn("{}",valid().toString());
        assertTrue(g.generate("上传限制",1,sources).isGrounded());verify(client,times(2)).generate(anyString(),anyString(),eq(0.0),any());
        verify(client).generate(contains("上次输出未通过校验"),anyString(),eq(0.0),any());
    }
    @Test void repeatedInvalidOutputNeverEscapesAsQuestions() {
        KnowledgeQuestionGenerator g=new KnowledgeQuestionGenerator();DeepSeekClient client=mock(DeepSeekClient.class);
        ReflectionTestUtils.setField(g,"client",client);ReflectionTestUtils.setField(g,"validator",validator);when(client.generate(anyString(),anyString(),anyDouble(),any())).thenReturn("{}");
        assertThrows(BusinessException.class,()->g.generate("上传限制",1,sources));verify(client,times(2)).generate(anyString(),anyString(),anyDouble(),any());
    }
    @Test void providerTruncationIsRejectedAndNativeSchemaIsSent() {
        DeepSeekClient client=new DeepSeekClient();ReflectionTestUtils.setField(client,"key","unit-test");
        MockRestServiceServer server=MockRestServiceServer.createServer((RestTemplate)ReflectionTestUtils.getField(client,"rest"));
        server.expect(requestTo("https://api.deepseek.com/responses"))
                .andExpect(jsonPath("$.text.format.type").value("json_schema"))
                .andExpect(jsonPath("$.text.format.schema.properties.grounded.type").value("boolean"))
                .andRespond(withSuccess("{\"status\":\"incomplete\",\"incomplete_details\":{\"reason\":\"max_output_tokens\"},\"output\":[]}",MediaType.APPLICATION_JSON));
        assertThrows(BusinessException.class,()->client.generate("JSON","input",0,new KnowledgeQuestionGenerator().schema()));server.verify();
    }
    @Test void rerankFailureFallsBackToFiveAuthorizedVectorResults() {
        KnowledgeReranker ranker=new KnowledgeReranker();QwenRerankClient client=mock(QwenRerankClient.class);ReflectionTestUtils.setField(ranker,"client",client);
        when(client.rerank(anyString(),anyList())).thenThrow(new BusinessException(50001,"offline"));
        List<Source> rows=new ArrayList<>();for(int i=0;i<8;i++){Source s=new Source();s.setText("owned-"+i);rows.add(s);}
        List<Source> result=ranker.select("q",rows,3);assertEquals(5,result.size());assertEquals("owned-0",result.get(0).getText());
    }
    @Test void questionEndpointAlwaysReturnsJsonWithoutAcceptHeader()throws Exception {
        com.yupi.yudada.controller.KnowledgeBaseController controller=new com.yupi.yudada.controller.KnowledgeBaseController();
        UserService users=mock(UserService.class);KnowledgeService knowledge=mock(KnowledgeService.class);
        when(users.getLoginUser(any())).thenReturn(com.yupi.yudada.regression.Fixtures.user(1));
        when(knowledge.questions(any(),any())).thenReturn(validator.parse(valid().toString(),sources,1));
        ReflectionTestUtils.setField(controller,"users",users);ReflectionTestUtils.setField(controller,"knowledge",knowledge);
        org.springframework.test.web.servlet.MockMvc mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/knowledge/questions")
                .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"上传规范\",\"count\":1}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.questions").isArray())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.questions[0].options[0].score").value(1));
    }
}
