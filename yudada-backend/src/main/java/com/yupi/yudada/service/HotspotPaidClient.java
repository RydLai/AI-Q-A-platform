package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import javax.annotation.Resource;
import java.util.*;

/** Official Search/Fetch only; never downloads user URLs on the application server. */
@Component
public class HotspotPaidClient {
    @Value("${ai.chat.api-key:}") private String key;
    @Resource private HotspotContent codec;
    private final ObjectMapper json=new ObjectMapper();
    private final RestTemplate rest;
    public HotspotPaidClient(){SimpleClientHttpRequestFactory factory=new SimpleClientHttpRequestFactory();factory.setConnectTimeout(10000);factory.setReadTimeout(90000);rest=new RestTemplate(factory);}
    public void requireConfigured(){codec.require(key!=null && !key.trim().isEmpty(),"请先配置 DeepSeek API Key");}
    private JsonNode post(String kind,ObjectNode body) {
        requireConfigured();HttpHeaders headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setBearerAuth(key.trim());
        try {
            String raw=rest.postForObject("https://api.deepseek.com/v1/tools/"+kind,new HttpEntity<>(json.writeValueAsString(body),headers),String.class);
            if(raw==null || raw.length()>1000000)throw new IllegalStateException();JsonNode result=json.readTree(raw);
            if(!result.isObject() || result.hasNonNull("error"))throw new IllegalStateException();return result;
        }catch(Exception e){throw new BusinessException(ErrorCode.OPERATION_ERROR,"搜索或抓取失败，请检查权限、余额和网络；未自动重试");}
    }
    @lombok.Data public static class SearchResult {private List<Map<String,String>> results;private boolean billable;}
    public SearchResult search(String query) {
        ObjectNode body=json.createObjectNode();body.put("query",query);body.put("count",5);body.put("need_content",false);
        JsonNode rows=post("search",body).path("results");if(!rows.isArray())throw new BusinessException(ErrorCode.OPERATION_ERROR,"搜索结果格式无效");
        List<Map<String,String>> result=new ArrayList<>();
        for(JsonNode row:rows) {
            if(result.size()>=5)break;
            try {Map<String,String> value=new LinkedHashMap<>();value.put("url",codec.url(row.path("url").asText()));
                value.put("title",limited(row.path("title").asText(),200));value.put("summary",limited(row.path("summary").asText(row.path("snippet").asText()),1000));
                value.put("publishedAt",limited(row.path("date").asText(""),40));result.add(value);
            }catch(BusinessException ignored){/* Unsafe/unusable URLs never become selectable sources. */}
        }
        SearchResult outcome=new SearchResult();outcome.setResults(result);outcome.setBillable(!rows.isEmpty());return outcome;
    }
    public Map<String,String> fetch(String url) {
        ObjectNode body=json.createObjectNode();body.put("url",codec.url(url));JsonNode result=post("fetch",body);
        codec.require(result.path("content").isTextual() && !result.path("content").asText().trim().isEmpty(),"网页没有可读取的正文");
        Map<String,String> value=new LinkedHashMap<>();value.put("title",limited(result.path("title").asText("来源资料"),200));value.put("url",url);
        value.put("text",limited(result.path("content").asText(),12000));value.put("publishedAt","");return value;
    }
    private String limited(String value,int max){return value.length()>max?value.substring(0,max):value;}
}
