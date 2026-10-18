package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="RUN_DEEPSEEK_SMOKE",matches="true")
class RagQuestionCloudTest {
    @Test void productionSchemaValidationAndRetryAcrossTemperatures()throws Exception {
        ObjectMapper mapper=new ObjectMapper();ArrayNode report=mapper.createArrayNode();
        List<String> topics=Arrays.asList("青岚平台2026版的每分钟和每日模型请求额度","青岚平台2026版的向量维度和索引距离");
        List<String> texts=Arrays.asList("青岚平台2026版普通用户每分钟允许12次模型请求。青岚平台2026版普通用户每日允许180次模型请求。",
                "青岚平台2026版资料向量维度为1024。青岚平台2026版资料索引使用COSINE距离。");
        for(int topic=0;topic<topics.size();topic++)for(double temperature:new double[]{0,0.2,0.7}) {
            DeepSeekClient client=spy(new DeepSeekClient());ReflectionTestUtils.setField(client,"key",System.getenv("DEEPSEEK_API_KEY"));
            KnowledgeQuestionGenerator generator=new KnowledgeQuestionGenerator();ReflectionTestUtils.setField(generator,"client",client);
            ReflectionTestUtils.setField(generator,"validator",new QuestionJsonValidator());ReflectionTestUtils.setField(generator,"temperature",temperature);
            Source source=new Source();source.setNumber(1);source.setDocumentId("synthetic");source.setText(texts.get(topic));
            long start=System.nanoTime();QuestionsResult result=generator.generate(topics.get(topic),2,Arrays.asList(source));
            assertTrue(result.isGrounded());assertEquals(2,result.getQuestions().size());
            long calls=mockingDetails(client).getInvocations().stream().filter(i->i.getMethod().getName().equals("generate")).count();
            ObjectNode row=report.addObject();row.put("topic",topics.get(topic));row.put("temperature",temperature);row.put("clientCalls",calls);row.put("ms",(System.nanoTime()-start)/1000000.0);row.put("valid",true);row.set("result",mapper.valueToTree(result));
            Files.createDirectories(Paths.get("experiments/results"));mapper.writerWithDefaultPrettyPrinter().writeValue(Paths.get("experiments/results/production-generation.json").toFile(),report);
        }
        DeepSeekClient client=new DeepSeekClient();ReflectionTestUtils.setField(client,"key",System.getenv("DEEPSEEK_API_KEY"));
        KnowledgeQuestionGenerator generator=new KnowledgeQuestionGenerator();ReflectionTestUtils.setField(generator,"client",client);ReflectionTestUtils.setField(generator,"validator",new QuestionJsonValidator());
        Source source=new Source();source.setNumber(1);source.setText(texts.get(0));
        QuestionsResult unknown=generator.generate("生产数据库密码是多少？",1,Arrays.asList(source));assertFalse(unknown.isGrounded());assertTrue(unknown.getQuestions().isEmpty());
    }
}
