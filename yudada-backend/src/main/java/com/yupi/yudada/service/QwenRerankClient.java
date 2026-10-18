package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import java.util.*;

/** Dedicated Qwen rerank client; text generation is handled by DeepSeekClient. */
@Component
public class QwenRerankClient {
    @Value("${knowledge.qwen.api-key:}") private String key;
    @Value("${knowledge.rerank.url:https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank}")
    private String rerankUrl="https://dashscope.aliyuncs.com/api/v1/services/rerank/text-rerank/text-rerank";
    @Value("${knowledge.rerank.model:qwen3-rerank}") private String rerankModel="qwen3-rerank";
    private final ObjectMapper mapper=new ObjectMapper();
    private final RestTemplate rest;
    public QwenRerankClient() {
        SimpleClientHttpRequestFactory factory=new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);factory.setReadTimeout(90000);rest=new RestTemplate(factory);
    }
    public List<Integer> rerank(String query,List<String> documents) {
        ObjectNode body=mapper.createObjectNode();body.put("model",rerankModel);
        ObjectNode input=body.putObject("input");input.put("query",query);input.set("documents",mapper.valueToTree(documents));
        body.putObject("parameters").put("top_n",documents.size());
        JsonNode rows=post(rerankUrl,body).path("output").path("results");
        if(!rows.isArray() || rows.size()!=documents.size())throw new BusinessException(ErrorCode.OPERATION_ERROR,"重排结果不完整");
        List<Integer> indices=new ArrayList<>();Set<Integer> seen=new HashSet<>();
        for(JsonNode row:rows) {
            JsonNode index=row.path("index"),score=row.path("relevance_score");
            if(!index.isIntegralNumber() || !index.canConvertToInt() || index.intValue()<0 || index.intValue()>=documents.size()
                    || !seen.add(index.intValue()) || !score.isNumber() || !Double.isFinite(score.doubleValue()))
                throw new BusinessException(ErrorCode.OPERATION_ERROR,"重排结果无效");
            indices.add(index.intValue());
        }
        return indices;
    }
    private JsonNode post(String url,JsonNode body) {
        if(key==null || key.trim().isEmpty())throw new BusinessException(ErrorCode.OPERATION_ERROR,"请配置 Qwen API Key");
        HttpHeaders headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setBearerAuth(key);
        try {
            String raw=rest.postForObject(url,new HttpEntity<>(mapper.writeValueAsString(body),headers),String.class);
            if(raw==null || raw.length()>250000)throw new IllegalStateException();
            JsonNode result=mapper.readTree(raw);
            if(result.has("error") || result.has("code"))throw new IllegalStateException();return result;
        }catch(Exception error){
            // Never log upstream bodies, credentials, question text or document fragments.
            throw new BusinessException(ErrorCode.OPERATION_ERROR,"Qwen 重排服务调用失败，请检查模型权限和网络");
        }
    }
}
