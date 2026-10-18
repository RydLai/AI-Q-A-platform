package com.yupi.yudada.service;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.yudada.mapper.KnowledgeDocumentMapper;
import com.yupi.yudada.model.entity.KnowledgeDocument;
import org.springframework.stereotype.Service;
import java.util.List;
@Service
public class KnowledgeDocumentRepository extends ServiceImpl<KnowledgeDocumentMapper,KnowledgeDocument> {
    public List<KnowledgeDocument> owned(Long userId) {
        return lambdaQuery().eq(KnowledgeDocument::getUserId,userId).orderByDesc(KnowledgeDocument::getCreateTime).list();
    }
    public KnowledgeDocument readyByDigest(Long userId,String digest) {
        return lambdaQuery().eq(KnowledgeDocument::getUserId,userId).eq(KnowledgeDocument::getFileDigest,digest)
                .eq(KnowledgeDocument::getStatus,"READY").last("LIMIT 1").one();
    }
    public boolean state(String id,String status,int chars,int chunks,String error) {
        return lambdaUpdate().eq(KnowledgeDocument::getId,id).set(KnowledgeDocument::getStatus,status)
                .set(KnowledgeDocument::getCharacterCount,chars).set(KnowledgeDocument::getChunkCount,chunks)
                .set(KnowledgeDocument::getErrorMessage,error).update();
    }
}
