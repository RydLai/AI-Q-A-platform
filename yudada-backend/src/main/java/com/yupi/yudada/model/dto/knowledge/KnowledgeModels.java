package com.yupi.yudada.model.dto.knowledge;
import com.yupi.yudada.model.entity.KnowledgeDocument;
import lombok.Data;
import java.util.*;
public final class KnowledgeModels {
    private KnowledgeModels() {}
    @Data public static class AskRequest {
        private String question;
        private List<String> documentIds;
    }
    @Data @lombok.EqualsAndHashCode(callSuper=true)
    public static class QuestionsRequest extends AskRequest {private Integer count=3;}
    @Data @lombok.EqualsAndHashCode(callSuper=true)
    public static class GroundedQuestion extends com.yupi.yudada.model.dto.question.QuestionContentDTO {
        private List<Integer> citations;
        private String evidence;
    }
    @Data public static class QuestionsResult {
        private boolean grounded;
        private String message;
        private List<GroundedQuestion> questions=new ArrayList<>();
        private List<Source> sources=new ArrayList<>();
    }
    @Data public static class DeleteRequest {private String documentId;}
    @Data public static class DocumentView {
        private String id;
        private String fileName;
        private Integer characterCount;
        private Integer chunkCount;
        private String status;
        private String errorMessage;
        private Date createTime;
        public static DocumentView from(KnowledgeDocument document) {
            DocumentView view=new DocumentView();view.setId(document.getId());view.setFileName(document.getFileName());
            view.setCharacterCount(document.getCharacterCount());view.setChunkCount(document.getChunkCount());
            view.setStatus(document.getStatus());view.setErrorMessage(document.getErrorMessage());
            view.setCreateTime(document.getCreateTime());return view;
        }
    }
    @Data public static class Source {
        private int number;
        private String documentId;
        private String fileName;
        private int chunkIndex;
        private double score;
        private String text;
    }
    @Data public static class Answer {
        private String question;
        private String answer;
        private boolean grounded;
        private List<Source> sources=new ArrayList<>();
    }
    @Data public static class Status {
        private boolean enabled;
        private boolean configured;
        private boolean connected;
        private String message;
    }
}
