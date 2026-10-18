package com.yupi.yudada.regression;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.mapper.*;
import com.yupi.yudada.model.dto.search.SearchModels.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.vo.AppVO;
import com.yupi.yudada.service.*;
import org.apache.lucene.search.TotalHits;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.common.text.Text;
import org.elasticsearch.core.TimeValue;
import org.elasticsearch.search.*;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SiteSearchRegressionTest {
    App approved(long id) {App a=new App();a.setId(id);a.setAppName("Java 编程基础");a.setReviewStatus(1);a.setIsDelete(0);return a;}
    Request request(){Request r=new Request();r.setSearchText("Java");r.setPageSize(2);return r;}
    @Test void conversionIncludesTitlesAndOptionsWithoutAnswerMetadata() {
        Question q=new Question();q.setQuestionContent(JSONUtil.toJsonStr(Fixtures.questions()));
        Document d=SiteSearchIndex.convert(approved(1),q);
        assertTrue(d.getQuestionText().contains("第一题"));assertTrue(d.getQuestionText().contains("选项一"));
        assertFalse(d.getQuestionText().contains("score"));assertFalse(d.getQuestionText().contains("result"));
        assertEquals(2,d.getQuestionTitles().size());
    }
    @Test void privateDeletedAndMalformedContentNeverLeaks() {
        App a=approved(1);a.setReviewStatus(0);assertNull(SiteSearchIndex.convert(a,null));
        a.setReviewStatus(1);a.setIsDelete(1);assertNull(SiteSearchIndex.convert(a,null));a.setIsDelete(0);
        Question q=new Question();q.setQuestionContent("private answer malformed JSON");Document d=SiteSearchIndex.convert(a,q);
        assertEquals("",d.getQuestionText());assertTrue(d.getQuestionTitles().isEmpty());
    }
    @Test void scopesHaveBoundedFuzzinessAndNoWildcardOrSqlIdLists() {
        String all=SiteSearchService.query("Java","all").toString(), app=SiteSearchService.query("Java","app").toString(), question=SiteSearchService.query("Java","question").toString();
        assertTrue(all.contains("max_expansions\" : 24"));assertTrue(all.contains("prefix_length\" : 1"));
        assertFalse(all.contains("wildcard"));assertFalse(all.contains("terms\""));
        assertFalse(app.contains("questionText"));assertFalse(question.contains("appName"));
        assertTrue(all.contains("reviewStatus"));assertTrue(all.contains("isDelete"));
        assertTrue(all.contains("appName^6.0"));assertTrue(all.contains("questionTitles^3.0"));assertFalse(all.contains("^6^"));
    }
    @Test void sourceUsesSnapshotAndSearchAfterWithoutDeepOffsets() {
        String json=SiteSearchService.source(request(),"pit",new Object[]{1.5,9007199254740999L,3}).toString();
        assertTrue(json.contains("search_after"));assertTrue(json.contains("9007199254740999"));assertTrue(json.contains("\"pit\""));
        assertFalse(json.contains("\"from\""));assertEquals(3,JSONUtil.parseObj(json).getInt("size"));
    }
    SearchCursorCodec.State state(SearchCursorCodec codec) {
        SearchCursorCodec.State s=new SearchCursorCodec.State();s.setPit("pit");s.setAfter(new Object[]{1.5,9007199254740999L,7});
        s.setFingerprint(codec.fingerprint("Java","all",2));s.setExpiresAt(System.currentTimeMillis()+120000);return s;
    }
    @Test void cursorPreservesLargeIdsAndRejectsTamperingAndQueryChanges() {
        SearchCursorCodec c=new SearchCursorCodec();SearchCursorCodec.State s=state(c);String token=c.encode(s);
        assertEquals(9007199254740999L,c.decode(token,s.getFingerprint(),false).getAfter()[1]);
        assertThrows(BusinessException.class,()->c.decode("x"+token,s.getFingerprint(),false));
        for(String fingerprint:Arrays.asList(c.fingerprint("Python","all",2),c.fingerprint("Java","question",2),c.fingerprint("Java","all",3)))
            assertThrows(BusinessException.class,()->c.decode(token,fingerprint,false));
        s.setExpiresAt(1);String expired=c.encode(s);assertThrows(BusinessException.class,()->c.decode(expired,null,false));assertNotNull(c.decode(expired,null,true));
    }
    @Test void requestBoundsAreEnforced() {
        SiteSearchService service=new SiteSearchService();Request r=request();r.setSearchText("  ");assertThrows(BusinessException.class,()->service.validate(r));
        r.setSearchText("Java");r.setPageSize(21);assertThrows(BusinessException.class,()->service.validate(r));r.setPageSize(2);r.setScope("other");assertThrows(BusinessException.class,()->service.validate(r));
    }
    SiteSearchStore store;AppService apps;SiteSearchService service;
    void init()throws Exception {
        store=mock(SiteSearchStore.class);apps=mock(AppService.class);service=new SiteSearchService();
        ReflectionTestUtils.setField(service,"store",store);ReflectionTestUtils.setField(service,"apps",apps);ReflectionTestUtils.setField(service,"cursors",new SearchCursorCodec());
        when(store.openSnapshot()).thenReturn("pit");
        when(apps.getAppVOPage(any(),any())).thenAnswer(i->{Page<App> input=i.getArgument(0);Page<AppVO> output=new Page<>();List<AppVO> list=new ArrayList<>();for(App app:input.getRecords()){AppVO v=new AppVO();v.setId(app.getId());list.add(v);}output.setRecords(list);return output;});
    }
    SearchHit hit(long id) {
        SearchHit h=new SearchHit((int)id,String.valueOf(id),null,null,null);h.matchedQueries(new String[]{"question"});
        h.sortValues(new Object[]{1.0,id,(int)id},new DocValueFormat[]{DocValueFormat.RAW,DocValueFormat.RAW,DocValueFormat.RAW});
        h.highlightFields(Collections.singletonMap("questionTitles",new HighlightField("questionTitles",new Text[]{new Text("<script>plain text</script>")})));return h;
    }
    void response(SearchHit... hits)throws Exception {
        SearchResponse r=mock(SearchResponse.class);when(r.getHits()).thenReturn(new SearchHits(hits,new TotalHits(hits.length,TotalHits.Relation.EQUAL_TO),1));when(r.getTook()).thenReturn(TimeValue.timeValueMillis(3));when(store.search(any())).thenReturn(r);
    }
    @Test void currentDatabaseReviewBlocksStaleSnapshotResults()throws Exception {
        init();response(hit(1),hit(2),hit(3));App revoked=approved(1);revoked.setReviewStatus(0);when(apps.listByIds(anyCollection())).thenReturn(Arrays.asList(revoked,approved(2)));
        Result result=service.search(request(),null);assertEquals(1,result.getRecords().size());assertEquals(2L,result.getRecords().get(0).getApp().getId());
        assertEquals("<script>plain text</script>",result.getRecords().get(0).getQuestionSnippets().get(0));assertTrue(result.isHasMore());assertNotNull(result.getNextCursor());assertFalse(result.isTotalExact());
        verify(apps).listByIds(Arrays.asList(1L,2L));verify(store,never()).closeSnapshot(any());
    }
    @Test void finalPageAndFailedFreshSearchReleaseSnapshot()throws Exception {
        init();response(hit(1));when(apps.listByIds(anyCollection())).thenReturn(Collections.singletonList(approved(1)));
        assertFalse(service.search(request(),null).isHasMore());verify(store).closeSnapshot("pit");
        reset(store);when(store.openSnapshot()).thenReturn("broken");when(store.search(any())).thenThrow(new java.io.IOException("offline"));
        assertThrows(BusinessException.class,()->service.search(request(),null));verify(store).closeSnapshot("broken");
    }
    @Test void bulkFailuresRetainTasksAndAcknowledgementUsesVersion()throws Exception {
        SiteSearchIndex index=new SiteSearchIndex();SearchTaskMapper tasks=mock(SearchTaskMapper.class);SearchSourceMapper source=mock(SearchSourceMapper.class);SiteSearchStore s=mock(SiteSearchStore.class);AppService app=mock(AppService.class);
        ReflectionTestUtils.setField(index,"store",s);ReflectionTestUtils.setField(index,"apps",app);ReflectionTestUtils.setField(index,"tasks",tasks);ReflectionTestUtils.setField(index,"source",source);ReflectionTestUtils.setField(index,"locks",new Fixtures.LocalLock());
        Task a=new Task();a.setAppId(1L);a.setVersion(7L);Task b=new Task();b.setAppId(2L);b.setVersion(9L);
        when(tasks.pending(50)).thenReturn(Arrays.asList(a,b));when(app.listByIds(anyCollection())).thenReturn(Collections.emptyList());when(s.alias()).thenReturn("test");when(s.write(eq("test"),anyMap())).thenReturn(Collections.singleton(1L));
        assertThrows(IllegalStateException.class,index::synchronize);verify(tasks).acknowledge(1L,7L);verify(tasks).failed(2L,9L);verify(tasks,never()).acknowledge(eq(2L),anyLong());
    }
    @Test void unsuccessfulRebuildNeverPublishesPartialIndex()throws Exception {
        SiteSearchIndex index=new SiteSearchIndex();SiteSearchStore s=mock(SiteSearchStore.class);SearchSourceMapper source=mock(SearchSourceMapper.class);
        ReflectionTestUtils.setField(index,"store",s);ReflectionTestUtils.setField(index,"source",source);ReflectionTestUtils.setField(index,"locks",new Fixtures.LocalLock());
        when(s.createGeneration()).thenReturn("new_generation");when(source.scan(0,100)).thenReturn(Collections.singletonList(approved(1)));when(source.latestQuestions(anyList())).thenReturn(Collections.emptyList());when(s.write(anyString(),anyMap())).thenReturn(Collections.emptySet());
        assertThrows(Exception.class,index::rebuild);verify(s,never()).publish(anyString());verify(s).discardGeneration("new_generation");
    }
}
