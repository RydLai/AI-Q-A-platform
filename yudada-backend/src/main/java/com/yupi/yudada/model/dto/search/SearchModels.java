package com.yupi.yudada.model.dto.search;
import com.yupi.yudada.model.vo.AppVO;
import lombok.Data;
import java.util.*;
public final class SearchModels {
    private SearchModels() {}
    @Data public static class Request {
        private String searchText;
        private String scope="all";
        private int pageSize=12;
        private String cursor;
    }
    @Data public static class CloseRequest {private String cursor;}
    @Data public static class Result {
        private List<Item> records=new ArrayList<>();
        private long total;
        private boolean totalExact;
        private boolean hasMore;
        private String nextCursor;
        private long tookMs;
    }
    @Data public static class Item {
        private AppVO app;
        private List<String> matchedIn=new ArrayList<>();
        private List<String> questionSnippets=new ArrayList<>();
    }
    @Data public static class Task {private Long appId;private Long version;}
    @Data public static class Document {
        private Long appId;
        private String appName;
        private String appDesc;
        private Integer reviewStatus;
        private int isDelete;
        private Long updateTime;
        private List<String> questionTitles=new ArrayList<>();
        private String questionText;
    }
}
