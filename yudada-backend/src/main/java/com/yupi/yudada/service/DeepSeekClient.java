package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.output.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import java.util.*;

/** Text generation only. Qwen embedding and rerank use their own credentials and endpoints. */
@Component
public class DeepSeekClient {
    @Value("${ai.chat.api-key:}") private String key;
    @Value("${ai.chat.model:deepseek-flash}") private String model="deepseek-flash";
    @Value("${ai.chat.base-url:https://api.deepseek.com}") private String baseUrl="https://api.deepseek.com";
    @Value("${ai.chat.max-output-tokens:6000}") private int maxOutputTokens=6000;
    @Value("${knowledge.generation.format:json_schema}") private String format="json_schema";
    private final ObjectMapper mapper=new ObjectMapper();
    private final RestTemplate rest;

    public DeepSeekClient() {
        SimpleClientHttpRequestFactory factory=new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);factory.setReadTimeout(90000);
        rest=new RestTemplate(factory);
    }

    public boolean configured(){return key!=null && !key.trim().isEmpty();}
    public void requireConfigured() {
        if(!configured())throw failure("请配置 DEEPSEEK_API_KEY 后使用 AI 功能");
        if(model==null || model.trim().isEmpty() || baseUrl==null || baseUrl.trim().isEmpty()
                || maxOutputTokens<1 || maxOutputTokens>32768)throw failure("DeepSeek 模型配置无效");
    }
    private void temperature(double value) {
        if(!Double.isFinite(value) || value<0 || value>1)throw failure("temperature 须为 0 至 1");
    }

    public Response<AiMessage> chat(List<ChatMessage> messages,double value) {
        temperature(value);requireConfigured();
        if(messages==null || messages.isEmpty())throw failure("对话内容不能为空");
        ObjectNode body=mapper.createObjectNode();body.put("model",model);body.put("temperature",value);
        body.put("max_tokens",maxOutputTokens);
        // DeepSeek defaults to thinking mode; explicitly disable it so temperature is effective.
        body.putObject("thinking").put("type","disabled");
        ArrayNode input=body.putArray("messages");
        for(ChatMessage message:messages) {
            String role,text;
            if(message instanceof SystemMessage){role="system";text=((SystemMessage)message).text();}
            else if(message instanceof UserMessage && ((UserMessage)message).hasSingleText()) {
                role="user";text=((UserMessage)message).singleText();
            }else if(message instanceof AiMessage && !((AiMessage)message).hasToolExecutionRequests()) {
                role="assistant";text=((AiMessage)message).text();
            }else throw failure("当前 AI 入口仅支持文本消息");
            if(text==null)throw failure("对话内容无效");
            input.addObject().put("role",role).put("content",text);
        }
        JsonNode result=post("/chat/completions",body),choice=result.path("choices").path(0);
        if(!"stop".equals(choice.path("finish_reason").asText()))throw failure("AI 输出未完整结束，请减少输入或题数后重试");
        JsonNode message=choice.path("message");
        if(message.hasNonNull("refusal") || message.path("tool_calls").size()>0)throw failure("AI 未返回可用文本");
        String content=text(message.path("content"));
        JsonNode usage=result.path("usage");
        TokenUsage tokens=usage.isObject()?new TokenUsage(usage.path("prompt_tokens").asInt(),usage.path("completion_tokens").asInt()):null;
        Map<String,Object> metadata=new LinkedHashMap<>();
        if(result.path("model").isTextual())metadata.put("model",result.path("model").asText());
        return Response.from(AiMessage.from(content),tokens,FinishReason.STOP,metadata);
    }

    /** Native Responses JSON Schema output, followed by the application's strict question validator. */
    public String generate(String system,String user,double value,JsonNode schema) {
        return generateDetailed(system,user,value,schema).getText();
    }
    @lombok.Data public static class Generated {
        private String text,model; private Integer inputTokens,outputTokens;
    }
    public String modelName(){return model;}
    public int generationTokenBound(String system,String user,JsonNode schema) {
        // Conservative UTF-8 byte bound, including JSON escaping and protocol overhead.
        return generationBody(system,user,0,schema).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length+4096+maxOutputTokens;
    }
    private ObjectNode generationBody(String system,String user,double value,JsonNode schema) {
        temperature(value);requireConfigured();
        if(!"json_schema".equals(format) && !"json_object".equals(format))throw failure("结构化输出配置无效");
        if("json_schema".equals(format) && (schema==null || !schema.isObject()))throw failure("缺少题目 JSON Schema");
        ObjectNode body=mapper.createObjectNode();body.put("model",model);body.put("instructions",system);
        body.put("input",user);body.put("temperature",value);body.put("max_output_tokens",maxOutputTokens);
        body.putObject("reasoning").put("effort","none");
        ObjectNode outputFormat=body.putObject("text").putObject("format");outputFormat.put("type",format);
        if("json_schema".equals(format)) {
            outputFormat.put("name","grounded_questions");outputFormat.set("schema",schema.deepCopy());
        }
        return body;
    }
    public Generated generateDetailed(String system,String user,double value,JsonNode schema) {
        ObjectNode body=generationBody(system,user,value,schema);
        JsonNode result=post("/responses",body);
        if(!"completed".equals(result.path("status").asText()) || result.hasNonNull("incomplete_details"))
            throw failure("题目输出未完整结束，请减少题数后重试");
        JsonNode output=result.path("output");
        if(!output.isArray())throw failure("题目输出格式无效");
        StringBuilder content=new StringBuilder();
        for(JsonNode item:output) {
            if("reasoning".equals(item.path("type").asText()))continue;
            if(!"message".equals(item.path("type").asText()) || !"assistant".equals(item.path("role").asText())
                    || (item.has("status") && !"completed".equals(item.path("status").asText())))throw failure("题目输出格式无效");
            if(!item.path("content").isArray())throw failure("题目输出格式无效");
            for(JsonNode part:item.path("content")) {
                if(!"output_text".equals(part.path("type").asText()))throw failure("模型未返回可用题目");
                content.append(text(part.path("text")));
            }
        }
        Generated generated=new Generated();generated.setText(text(mapper.getNodeFactory().textNode(content.toString())));
        generated.setModel(result.path("model").asText(model));JsonNode usage=result.path("usage");
        if(usage.path("input_tokens").canConvertToInt())generated.setInputTokens(usage.path("input_tokens").intValue());
        if(usage.path("output_tokens").canConvertToInt())generated.setOutputTokens(usage.path("output_tokens").intValue());
        return generated;
    }

    private String text(JsonNode value) {
        if(!value.isTextual() || value.asText().trim().isEmpty() || value.asText().length()>100000)throw failure("AI 输出为空或格式无效");
        return value.asText();
    }
    private JsonNode post(String path,JsonNode body) {
        HttpHeaders headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setBearerAuth(key.trim());
        try {
            String raw=rest.postForObject(baseUrl.trim().replaceAll("/+$","")+path,new HttpEntity<>(mapper.writeValueAsString(body),headers),String.class);
            if(raw==null || raw.length()>250000)throw new IllegalStateException();
            JsonNode result=mapper.readTree(raw);
            if(!result.isObject() || result.hasNonNull("error"))throw new IllegalStateException();
            return result;
        }catch(HttpStatusCodeException error) {
            // Do not propagate upstream bodies: they can contain keys, prompts or document text.
            switch(error.getRawStatusCode()) {
                case 401:throw failure("DeepSeek API Key 无效或已失效");
                case 402:throw failure("DeepSeek 账户余额不足");
                case 429:throw failure("DeepSeek 请求达到限速，请稍后重试");
                default:throw failure("DeepSeek 服务调用失败，请检查模型权限与网络");
            }
        }catch(Exception error){throw failure("DeepSeek 服务调用失败，请检查模型权限与网络");}
    }
    private BusinessException failure(String message){return new BusinessException(ErrorCode.OPERATION_ERROR,message);}
}
