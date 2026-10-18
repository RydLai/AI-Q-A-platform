package com.yupi.yudada.model.entity;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.util.Date;
@Data @TableName("knowledge_document")
public class KnowledgeDocument {
    @TableId private String id;
    private Long userId;
    private String fileName;
    private String fileDigest;
    private Integer characterCount;
    private Integer chunkCount;
    private String status;
    private String errorMessage;
    private Date createTime;
    private Date updateTime;
}
