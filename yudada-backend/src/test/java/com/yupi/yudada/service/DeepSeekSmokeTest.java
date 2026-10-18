package com.yupi.yudada.service;

import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.Source;
import dev.langchain4j.data.message.UserMessage;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit opt-in only: at most two DeepSeek requests, fixed synthetic input, no retries or retrieval calls. */
@EnabledIfEnvironmentVariable(named="RUN_DEEPSEEK_SMOKE",matches="true")
class DeepSeekSmokeTest {
    DeepSeekClient client() {
        DeepSeekClient client=new DeepSeekClient();ReflectionTestUtils.setField(client,"key",System.getenv("DEEPSEEK_API_KEY"));
        ReflectionTestUtils.setField(client,"maxOutputTokens",2048);return client;
    }
    @Test void onePlainChatRequest() {
        assertEquals("OK",client().chat(Collections.singletonList(UserMessage.from("连接测试，请只返回英文大写 OK，不要返回任何其他内容。")),0).content().text().trim());
    }
    @Test void oneNativeSchemaQuestionRequest() {
        Source source=new Source();source.setNumber(1);source.setDocumentId("synthetic");source.setText("青岚平台上传文档上限为10MB。");
        String system="你是资料出题助手。只返回符合给定 JSON Schema 的 JSON。仅依据用户资料出1道单选题，grounded=true。"
                +"必须有A/B/C/D四个选项，恰好一个score=1，其余为0，正确选项value必须是10MB。citations=[1]。"
                +"evidence必须逐字等于青岚平台上传文档上限为10MB。不要使用任何外部知识。";
        String raw=client().generate(system,"来源[1]：青岚平台上传文档上限为10MB。主题：文档上传上限。",0,new KnowledgeQuestionGenerator().schema());
        assertEquals(1,new QuestionJsonValidator().parse(raw,Collections.singletonList(source),1).getQuestions().size());
    }
}
