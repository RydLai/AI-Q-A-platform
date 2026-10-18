package com.yupi.yudada.service;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.Status;
import dev.langchain4j.data.document.Metadata;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.dashscope.QwenEmbeddingModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.store.embedding.EmbeddingStore;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Service;
import java.util.*;
@Service @Slf4j
public class KnowledgeGateway {
    @Autowired private ObjectProvider<EmbeddingModel> embeddings;
    @Autowired private ObjectProvider<EmbeddingStore<TextSegment>> stores;
    @Value("${knowledge.enabled:false}") private boolean enabled;
    @Value("${knowledge.qwen.api-key:}") private String key;
    @Value("${knowledge.milvus.uri:}") private String uri;
    @Value("${knowledge.milvus.token:}") private String token;
    public Status status() {
        Status result=new Status();result.setEnabled(enabled);
        result.setConfigured(enabled && StringUtils.isNoneBlank(key,uri,token));
        result.setMessage(!enabled?"知识库未启用":StringUtils.isBlank(key)?"请配置有效的 Qwen API Key":
                StringUtils.isAnyBlank(uri,token)?"请配置在线 Milvus 地址和 Token":"已配置，可以上传资料并检查连接");return result;
    }
    public void requireConfigured() {
        Status status=status();if(!status.isConfigured()) throw new BusinessException(ErrorCode.OPERATION_ERROR,status.getMessage());
    }
    public EmbeddingStore<TextSegment> store() {
        if(!enabled || StringUtils.isAnyBlank(uri,token)) throw new BusinessException(ErrorCode.OPERATION_ERROR,"请启用并配置在线 Milvus");
        try {return stores.getObject();} catch(Exception error) {throw failure("在线 Milvus 连接失败，请检查地址、Token 与网络",error);}
    }
    public List<Embedding> embedDocuments(List<TextSegment> segments) {
        requireConfigured();
        try {
            List<Embedding> vectors=embeddings.getObject().embedAll(segments).content();
            if(vectors==null || vectors.size()!=segments.size() || vectors.stream().anyMatch(v->v.dimension()!=1024))
                throw new IllegalStateException("Unexpected embedding dimensions");return vectors;
        } catch(BusinessException error) {throw error;}
        catch(Exception error) {
            String message=String.valueOf(error.getMessage()).toLowerCase(Locale.ROOT);
            throw failure(message.contains("invalid_api_key") || message.contains("invalidapikey") || message.contains("401")
                    ?"Qwen API Key 无效，请更新本机私有配置":"文档向量化失败，请检查 Qwen 模型权限与网络",error);
        }
    }
    public Embedding embedQuestion(String question) {
        TextSegment query=TextSegment.from(question,Metadata.from(QwenEmbeddingModel.TYPE_KEY,QwenEmbeddingModel.TYPE_QUERY));
        return embedDocuments(Collections.singletonList(query)).get(0);
    }
    public BusinessException failure(String message,Exception error) {
        log.warn("Knowledge provider operation failed: {}",error.getClass().getSimpleName());
        return new BusinessException(ErrorCode.OPERATION_ERROR,message);
    }
}
