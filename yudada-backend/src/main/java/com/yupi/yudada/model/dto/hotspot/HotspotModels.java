package com.yupi.yudada.model.dto.hotspot;

import lombok.Data;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import java.util.*;
import java.math.BigDecimal;

public final class HotspotModels {
    private HotspotModels() {}
    @Data public static class Source {
        private int number; private String title; private String url; private String publishedAt; private String text;
    }
    @Data public static class Question extends QuestionContentDTO {
        private int stage; private String explanation; private List<Integer> citations; private String evidence;
    }
    @Data public static class Content {
        private String title; private String summary; private String category="科技"; private String eventDate;
        private List<Source> sources=new ArrayList<>(); private List<Question> questions=new ArrayList<>();
    }
    @Data public static class Topic {
        private String id,title,summary,category,eventDate,status,draftJson;
        private int revision,publishedVersion,searchRevision,searchDirty; private Date createTime,updateTime;
    }
    @Data public static class Version {private String topicId,contentJson;private int version;}
    @Data public static class Card {
        private String id,title,summary,category,eventDate; private int version;
    }
    @Data public static class Editor {private String id,status;private int revision,publishedVersion;private Content content;}
    @Data public static class Save {private String id;private int revision;private Content content;}
    @Data public static class Change {private String id;private int revision;private boolean reviewed;}
    @Data public static class CallRequest {
        private String requestId,topicId,kind,query,url; private int revision;private boolean confirmed;
    }
    @Data public static class CallPayload {private String query,url;private int revision;private Content content;}
    @Data public static class Call {
        private String id,topicId,kind,status,requestHash,requestJson,resultJson,model,errorMessage;
        private Long adminId;private int reservedTokens;private Integer inputTokens,outputTokens;
        private BigDecimal estimatedFee; private Date createTime,updateTime;
    }
    @Data public static class CallView {
        private String id,topicId,kind,status,model,errorMessage; private Object result;
        private int reservedTokens;private Integer inputTokens,outputTokens;private BigDecimal estimatedFee;
        private Date createTime,updateTime;
    }
    @Data public static class Attempt {
        private String id,topicId,status,draftJson,resultsJson;private Long userId;private int version,stage;
    }
    @Data public static class OptionView {private String key,value;}
    @Data public static class QuestionView {private String title;private List<OptionView> options;}
    @Data public static class Review {
        private String title,selected,correctAnswer,explanation,evidence;private boolean correct;
        private List<Source> sources=new ArrayList<>();
    }
    @Data public static class StageResult {
        private String requestId;private int stage,correctCount;private boolean passed;
        private List<String> choices;private List<Review> reviews;
    }
    @Data public static class AttemptView {
        private String id,topicId,title,status;private int version,stage,stars,correctCount;
        private boolean rewarded;private List<String> draftChoices;private List<QuestionView> questions;
        private List<StageResult> results;
    }
    @Data public static class Start {private String topicId;private boolean replay;}
    @Data public static class AnswerRequest {
        private String attemptId,requestId;private int stage;private List<String> choices;
    }
    @Data public static class Budget {
        private String day;private int calls;private long reservedTokens;
    }
}
