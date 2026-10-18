package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yudada.MainApplication;
import com.yupi.yudada.mapper.*;
import com.yupi.yudada.model.dto.search.SearchModels.*;
import com.yupi.yudada.model.entity.*;
import org.elasticsearch.action.admin.indices.delete.DeleteIndexRequest;
import org.elasticsearch.action.admin.indices.refresh.RefreshRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.search.SearchHit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.util.ReflectionTestUtils;
import javax.annotation.Resource;
import javax.sql.DataSource;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in real MySQL/Redis/Elasticsearch test. Does not call AI, embedding, rerank or Milvus APIs. */
@EnabledIfEnvironmentVariable(named="RUN_SEARCH_INTEGRATION",matches="true")
@SpringBootTest(classes=MainApplication.class,webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties={"knowledge.enabled=false","canal.enabled=false","search.sync.enabled=false"})
@DirtiesContext
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SiteSearchIntegrationTest {
    @Resource AppService apps;
    @Resource QuestionService questions;
    @Resource SearchSourceMapper source;
    @Resource SearchTaskMapper tasks;
    @Resource SiteSearchIndex index;
    @Resource SiteSearchStore store;
    @Resource SiteSearchService search;
    @Resource RestHighLevelClient client;
    @Resource DataSource dataSource;
    @Resource TestRestTemplate http;
    private static final Map<String,Object> report=new LinkedHashMap<>();
    private final ObjectMapper json=new ObjectMapper();
    Request request(String keyword,String scope,int size){Request r=new Request();r.setSearchText(keyword);r.setScope(scope);r.setPageSize(size);return r;}
    void flush()throws Exception{index.synchronize();client.indices().refresh(new RefreshRequest(store.alias()),RequestOptions.DEFAULT);}
    App app(long owner,String name,int review){App a=new App();a.setAppName(name);a.setAppDesc("全站搜索同步测试专用");a.setUserId(owner);a.setAppType(0);a.setScoringStrategy(0);a.setReviewStatus(review);apps.save(a);return a;}
    Question question(long owner,Long appId,String title){Question q=new Question();q.setAppId(appId);q.setUserId(owner);q.setQuestionContent("[{\"title\":\""+title+"\",\"options\":[{\"key\":\"A\",\"value\":\"检索词选项\",\"score\":1},{\"key\":\"B\",\"value\":\"其他选项\",\"score\":0}]}]");questions.save(q);return q;}
    @Test @Order(1) void publicSearchAndReliableIncrementalSynchronization()throws Exception {
        JdbcTemplate db=new JdbcTemplate(dataSource);long owner=db.queryForObject("SELECT id FROM user WHERE userAccount='admin' AND isDelete=0",Long.class);
        List<Long> ids=new ArrayList<>();String marker="searchcanary"+UUID.randomUUID().toString().replace("-","");
        try {
            if(!store.ready())index.rebuild();
            App first=app(owner,"Java 编程基础 "+marker,1);ids.add(first.getId());
            App second=app(owner,"Python 编程基础 "+marker,1);ids.add(second.getId());
            App hidden=app(owner,"未审核 "+marker,0);ids.add(hidden.getId());
            Question old=question(owner,first.getId(),"oldquestion"+marker);Question latest=question(owner,first.getId(),"量子纠缠 "+marker);
            question(owner,second.getId(),"量子纠缠 "+marker);question(owner,hidden.getId(),"量子纠缠 "+marker);
            assertEquals(latest.getId(),source.latestQuestions(Collections.singletonList(first.getId())).get(0).getId());
            Task pending=tasks.pending(50).stream().filter(t->t.getAppId().equals(first.getId())).findFirst().get();
            tasks.touch(first.getId());assertEquals(0,tasks.acknowledge(first.getId(),pending.getVersion()));
            flush();
            Result byQuestion=search.search(request("量子纠缠","question",20),null);
            assertEquals(2,byQuestion.getRecords().stream().filter(i->ids.contains(i.getApp().getId())).count());
            assertEquals(0,search.search(request("oldquestion"+marker,"question",20),null).getRecords().size());
            Result page=search.search(request(marker,"all",1),null);assertEquals(1,page.getRecords().size());assertTrue(page.isHasMore());
            Request next=request(marker,"all",1);next.setCursor(page.getNextCursor());Result page2=search.search(next,null);
            assertEquals(1,page2.getRecords().size());assertNotEquals(page.getRecords().get(0).getApp().getId(),page2.getRecords().get(0).getApp().getId());assertFalse(page2.isHasMore());
            Map response=http.postForObject("/search/apps",request("程基","app",20),Map.class);assertEquals(0,((Number)response.get("code")).intValue());
            assertTrue(search.search(request("程基","app",20),null).getRecords().stream().anyMatch(i->ids.contains(i.getApp().getId())));
            assertTrue(search.search(request("Jvaa","app",20),null).getRecords().stream().anyMatch(i->i.getApp().getId().equals(first.getId())));
            Map forbidden=http.postForObject("/search/rebuild",Collections.emptyMap(),Map.class);assertNotEquals(0,((Number)forbidden.get("code")).intValue());
            App revoke=new App();revoke.setId(first.getId());revoke.setReviewStatus(0);apps.updateById(revoke);
            assertFalse(search.search(request(marker,"all",20),null).getRecords().stream().anyMatch(i->i.getApp().getId().equals(first.getId())));
            flush();
            revoke.setReviewStatus(1);revoke.setAppName("renamed"+marker);apps.updateById(revoke);questions.removeById(latest.getId());flush();
            assertEquals(first.getId(),search.search(request("oldquestion"+marker,"question",20),null).getRecords().get(0).getApp().getId());
            assertEquals(first.getId(),search.search(request("renamed"+marker,"app",20),null).getRecords().get(0).getApp().getId());
            apps.removeById(first.getId());flush();assertTrue(search.search(request("renamed"+marker,"app",20),null).getRecords().isEmpty());
            assertTrue(source.latestQuestions(Collections.singletonList(first.getId())).get(0).getId().equals(old.getId()));
            report.put("functionalChecks",Arrays.asList("latest question only","question -> app deduplication","Chinese substring","English typo","cursor pagination","current DB review recheck","review/rename/question delete/app delete outbox sync","public HTTP search","rebuild requires admin"));
            report.put("modelApiCalls",0);
            Files.createDirectories(Paths.get("experiments/site-search"));json.writerWithDefaultPrettyPrinter().writeValue(Paths.get("experiments/site-search/functional-results.json").toFile(),report);
        }finally {
            for(Long id:ids){db.update("DELETE FROM question WHERE appId=?",id);db.update("DELETE FROM app WHERE id=?",id);tasks.touch(id);}
            if(store.ready())flush();
        }
    }
    @Test @Order(2) void boundedBenchmarkAndPaginationPastTenThousand()throws Exception {
        SiteSearchStore benchmark=new SiteSearchStore();String alias="site_search_bench_"+UUID.randomUUID().toString().substring(0,8);
        ReflectionTestUtils.setField(benchmark,"client",client);ReflectionTestUtils.setField(benchmark,"alias",alias);String generation=null,pit=null;
        try {
            generation=benchmark.createGeneration();int count=12000;long buildStart=System.nanoTime();
            for(int start=0;start<count;start+=100){Map<Long,Document> batch=new LinkedHashMap<>();for(int n=start;n<Math.min(start+100,count);n++){
                Document d=new Document();d.setAppId(1000000000L+n);d.setAppName("Java 编程基础 "+n);d.setAppDesc("计算机基础与程序设计练习，覆盖数据结构、网络和数据库。");d.setReviewStatus(1);d.setUpdateTime(System.currentTimeMillis());
                d.setQuestionTitles(Arrays.asList("二叉树遍历的时间复杂度是什么", "数据库事务隔离级别有哪些", "Java 线程如何实现并发控制"));d.setQuestionText("二叉树遍历的时间复杂度是什么 线性 对数 常数 数据库事务隔离级别有哪些 读已提交 可重复读 Java 线程如何实现并发控制 synchronized volatile 锁");batch.put(d.getAppId(),d);
            }assertEquals(batch.size(),benchmark.write(generation,batch).size());}
            benchmark.publish(generation);report.put("benchmarkDocuments",count);report.put("bulkBuildMs",(System.nanoTime()-buildStart)/1000000);
            Map<String,Object> queries=new LinkedHashMap<>();
            for(String keyword:Arrays.asList("Java","程基","二叉树","Jvaa","没有这样的词zzzz")){
                pit=benchmark.openSnapshot();Request r=request(keyword,"all",20);List<Long> latency=new ArrayList<>();long hits=0;
                for(int run=0;run<15;run++){long started=System.nanoTime();SearchResponse response=benchmark.search(SiteSearchService.source(r,pit,null));latency.add((System.nanoTime()-started)/1000000);assertFalse(response.isTimedOut());assertEquals(0,response.getFailedShards());if(response.pointInTimeId()!=null)pit=response.pointInTimeId();hits=response.getHits().getTotalHits().value;}
                benchmark.closeSnapshot(pit);pit=null;Collections.sort(latency);Map<String,Object> stats=new LinkedHashMap<>();stats.put("p50RoundTripMs",latency.get(7));stats.put("p95RoundTripMs",latency.get(14));stats.put("trackedHits",hits);queries.put(keyword,stats);
                if(!keyword.startsWith("没有"))assertTrue(hits>=10000,keyword);else assertEquals(0,hits);
            }
            report.put("queries",queries);pit=benchmark.openSnapshot();Object[] after=null;Set<String> seen=new HashSet<>();long pagingStart=System.nanoTime();
            for(int page=0;page<601;page++){
                SearchResponse response=benchmark.search(SiteSearchService.source(request("Java","all",20),pit,after));if(response.pointInTimeId()!=null)pit=response.pointInTimeId();SearchHit[] hits=response.getHits().getHits();int take=Math.min(20,hits.length);
                for(int i=0;i<take;i++)assertTrue(seen.add(hits[i].getId()),"duplicate app across cursor pages");
                if(hits.length<=20)break;after=hits[take-1].getSortValues();
            }
            assertEquals(count,seen.size());report.put("cursorUniqueDocuments",seen.size());report.put("cursorTraversalMs",(System.nanoTime()-pagingStart)/1000000);
            report.put("conditions","Single client over SSH tunnel, 1 shard, 0 replicas, ES 7.17.29 heap 256 MB; synthetic short app/question documents. Not a production concurrency or million-document capacity test.");
            report.put("measuredAt",new Date().toString());Files.createDirectories(Paths.get("experiments/site-search"));json.writerWithDefaultPrettyPrinter().writeValue(Paths.get("experiments/site-search/results.json").toFile(),report);
        }finally {
            benchmark.closeSnapshot(pit);
            if(generation!=null && generation.startsWith(alias+"_v1_"))client.indices().delete(new DeleteIndexRequest(generation),RequestOptions.DEFAULT);
        }
    }
}
