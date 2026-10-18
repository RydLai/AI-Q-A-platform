package com.yupi.yudada.service;

import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.mapper.HotspotMapper;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.search.*;
import org.elasticsearch.client.*;
import org.elasticsearch.client.indices.*;
import org.elasticsearch.index.query.*;
import org.elasticsearch.common.unit.Fuzziness;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.xcontent.XContentType;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import javax.annotation.Resource;
import java.util.*;

@Service @lombok.extern.slf4j.Slf4j
public class HotspotSearch {
    static final String INDEX="hot_topic_search_v1";
    @Resource private RestHighLevelClient client;
    @Resource private HotspotMapper db;
    @Resource private HotspotService topics;
    @Resource private HotspotContent codec;
    private long nextAttempt;
    private void ready() throws Exception {
        if(client.indices().exists(new GetIndexRequest(INDEX),RequestOptions.DEFAULT))return;
        String mapping="{\"settings\":{\"number_of_shards\":1,\"number_of_replicas\":0,\"index.max_ngram_diff\":18,\"analysis\":{\"analyzer\":{\"partial\":{\"tokenizer\":\"parts\",\"filter\":[\"lowercase\"]}},\"tokenizer\":{\"parts\":{\"type\":\"ngram\",\"min_gram\":2,\"max_gram\":20,\"token_chars\":[\"letter\",\"digit\"]}}}},\"mappings\":{\"dynamic\":\"strict\",\"properties\":{\"version\":{\"type\":\"integer\"},\"revision\":{\"type\":\"integer\"},\"title\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\",\"fields\":{\"partial\":{\"type\":\"text\",\"analyzer\":\"partial\",\"search_analyzer\":\"standard\"}}},\"summary\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\"},\"questions\":{\"type\":\"text\",\"analyzer\":\"ik_max_word\",\"search_analyzer\":\"ik_smart\"}}}}";
        try{client.indices().create(new CreateIndexRequest(INDEX).source(mapping,XContentType.JSON),RequestOptions.DEFAULT);}
        catch(Exception error){if(!client.indices().exists(new GetIndexRequest(INDEX),RequestOptions.DEFAULT))throw error;}
    }
    @Scheduled(initialDelay=20000,fixedDelay=10000)
    public void synchronize() {
        if(System.currentTimeMillis()<nextAttempt)return;
        try {
            List<Topic> rows=db.dirty();if(rows.isEmpty())return;ready();
            for(Topic row:rows) {
                if(!"PUBLISHED".equals(row.getStatus()))client.delete(new DeleteRequest(INDEX,row.getId()),RequestOptions.DEFAULT);
                else {
                    Version version=db.versionAt(row.getId(),row.getPublishedVersion());Content content=codec.read(version.getContentJson(),Content.class);
                    Map<String,Object> doc=new LinkedHashMap<>();doc.put("title",content.getTitle());doc.put("summary",content.getSummary());doc.put("version",row.getPublishedVersion());doc.put("revision",row.getSearchRevision());
                    List<String> titles=new ArrayList<>();for(Question question:content.getQuestions())titles.add(question.getTitle());doc.put("questions",titles);
                    client.index(new IndexRequest(INDEX).id(row.getId()).source(codec.write(doc),XContentType.JSON),RequestOptions.DEFAULT);
                }
                db.indexed(row.getId(),row.getSearchRevision());
            }
        }catch(Exception error){nextAttempt=System.currentTimeMillis()+60000;log.warn("Hotspot search synchronization deferred: {}",error.getClass().getSimpleName());}
    }
    public List<Card> search(String text,int page) {
        codec.require(text!=null && !text.trim().isEmpty() && text.length()<=80 && page>=1 && page<=100,"关键词或页码无效");
        try {
            if(!client.indices().exists(new GetIndexRequest(INDEX),RequestOptions.DEFAULT))return Collections.emptyList();
            BoolQueryBuilder query=QueryBuilders.boolQuery().minimumShouldMatch(1)
                    .should(QueryBuilders.multiMatchQuery(text.trim()).field("title",5).field("summary",2).field("questions",2).fuzziness(Fuzziness.AUTO).prefixLength(1).maxExpansions(24).minimumShouldMatch("75%"))
                    .should(QueryBuilders.matchPhraseQuery("title",text.trim()).boost(5));
            if(text.trim().length()>=2)query.should(QueryBuilders.matchQuery("title.partial",text.trim().toLowerCase(Locale.ROOT)).analyzer("keyword").minimumShouldMatch("100%").boost(.4f));
            SearchResponse response=client.search(new SearchRequest(INDEX).source(new SearchSourceBuilder().query(query).from((page-1)*12).size(12)).allowPartialSearchResults(false),RequestOptions.DEFAULT);
            if(response.isTimedOut() || response.getFailedShards()>0)throw new IllegalStateException();
            List<Card> result=new ArrayList<>();
            for(SearchHit hit:response.getHits()) {
                Topic current=db.topic(hit.getId());Map<String,Object> doc=hit.getSourceAsMap();
                if(current!=null && "PUBLISHED".equals(current.getStatus()) && Objects.equals(doc.get("version"),current.getPublishedVersion()) && Objects.equals(doc.get("revision"),current.getSearchRevision()))result.add(topics.card(current));
            }
            return result;
        }catch(Exception error){throw new BusinessException(ErrorCode.OPERATION_ERROR,"热点搜索暂不可用，请稍后重试");}
    }
    public void rebuild(){db.rebuild();}
}
