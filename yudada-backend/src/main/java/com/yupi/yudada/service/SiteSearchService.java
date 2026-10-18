package com.yupi.yudada.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.*;
import com.yupi.yudada.model.dto.search.SearchModels.*;
import com.yupi.yudada.model.entity.App;
import com.yupi.yudada.model.vo.AppVO;
import org.apache.lucene.search.TotalHits;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.common.text.Text;
import org.elasticsearch.common.unit.Fuzziness;
import org.elasticsearch.core.TimeValue;
import org.elasticsearch.index.query.*;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.*;
import org.elasticsearch.search.fetch.subphase.highlight.*;
import org.elasticsearch.search.sort.SortOrder;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.*;
import java.util.stream.Collectors;

@Service @lombok.extern.slf4j.Slf4j
public class SiteSearchService {
    @Resource private SiteSearchStore store;
    @Resource private SearchCursorCodec cursors;
    @Resource private AppService apps;
    public void validate(Request request) {
        ThrowUtils.throwIf(request==null || request.getSearchText()==null,ErrorCode.PARAMS_ERROR,"请输入搜索内容");
        request.setSearchText(request.getSearchText().trim());
        ThrowUtils.throwIf(request.getSearchText().isEmpty() || request.getSearchText().length()>80 || request.getSearchText().matches("(?s).*[\\x00-\\x1F].*"),ErrorCode.PARAMS_ERROR,"搜索内容须为 1 至 80 字符");
        ThrowUtils.throwIf(!Arrays.asList("all","app","question").contains(request.getScope()) || request.getPageSize()<1 || request.getPageSize()>20,ErrorCode.PARAMS_ERROR,"搜索范围或分页大小无效");
    }
    public static BoolQueryBuilder query(String text,String scope) {
        BoolQueryBuilder alternatives=QueryBuilders.boolQuery().minimumShouldMatch(1);
        if(!"question".equals(scope)) {
            BoolQueryBuilder app=QueryBuilders.boolQuery().minimumShouldMatch(1).queryName("app");
            app.should(QueryBuilders.multiMatchQuery(text).field("appName",6).field("appDesc",2).fuzziness(Fuzziness.AUTO).prefixLength(1).maxExpansions(24).minimumShouldMatch("75%"));
            app.should(QueryBuilders.matchPhraseQuery("appName",text).boost(6));app.should(QueryBuilders.termQuery("appName.raw",text).boost(10));
            if(text.length()>=2)app.should(QueryBuilders.matchQuery("appName.partial",text).minimumShouldMatch("100%").boost(0.4f));alternatives.should(app);
        }
        if(!"app".equals(scope)) {
            BoolQueryBuilder question=QueryBuilders.boolQuery().minimumShouldMatch(1).queryName("question");
            question.should(QueryBuilders.multiMatchQuery(text).field("questionTitles",3).field("questionText",1).fuzziness(Fuzziness.AUTO).prefixLength(1).maxExpansions(24).minimumShouldMatch("75%"));
            question.should(QueryBuilders.matchPhraseQuery("questionTitles",text).boost(3));
            if(text.length()>=2)question.should(QueryBuilders.matchQuery("questionTitles.partial",text).minimumShouldMatch("100%").boost(0.3f));alternatives.should(question);
        }
        return QueryBuilders.boolQuery().filter(QueryBuilders.termQuery("reviewStatus",1)).filter(QueryBuilders.termQuery("isDelete",0)).must(alternatives);
    }
    public static SearchSourceBuilder source(Request request,String pit,Object[] after) {
        HighlightBuilder highlight=new HighlightBuilder().preTags("").postTags("").requireFieldMatch(false)
                .field(new HighlightBuilder.Field("questionTitles").fragmentSize(140).numOfFragments(2))
                .field(new HighlightBuilder.Field("questionText").fragmentSize(140).numOfFragments(2));
        SearchSourceBuilder source=new SearchSourceBuilder().query(query(request.getSearchText(),request.getScope())).size(request.getPageSize()+1)
                .pointInTimeBuilder(new PointInTimeBuilder(pit).setKeepAlive("2m")).sort("_score",SortOrder.DESC).sort("appId",SortOrder.DESC)
                .fetchSource(new String[]{"appId"},new String[0]).trackTotalHitsUpTo(10000).timeout(TimeValue.timeValueSeconds(3)).highlighter(highlight);
        if(after!=null)source.searchAfter(after);return source;
    }
    public Result search(Request request,HttpServletRequest servlet) {
        validate(request);String fingerprint=cursors.fingerprint(request.getSearchText(),request.getScope(),request.getPageSize());
        boolean fresh=request.getCursor()==null || request.getCursor().isEmpty();String pit=null;
        try {
            Object[] after=null;
            if(fresh)pit=store.openSnapshot();
            else {SearchCursorCodec.State state=cursors.decode(request.getCursor(),fingerprint,false);pit=state.getPit();after=state.getAfter();}
            SearchResponse response=store.search(source(request,pit,after));
            if(response.isTimedOut() || response.getFailedShards()>0)throw new BusinessException(ErrorCode.OPERATION_ERROR,"搜索超时，请缩短关键词后重试");
            if(response.pointInTimeId()!=null)pit=response.pointInTimeId();
            SearchHit[] hits=response.getHits().getHits();int examined=Math.min(hits.length,request.getPageSize());
            List<Long> ids=new ArrayList<>();for(int i=0;i<examined;i++)ids.add(Long.valueOf(hits[i].getId()));
            Map<Long,App> current=new HashMap<>();if(!ids.isEmpty())for(App app:apps.listByIds(ids))
                if(Integer.valueOf(1).equals(app.getReviewStatus()) && !Integer.valueOf(1).equals(app.getIsDelete()))current.put(app.getId(),app);
            Page<App> page=new Page<>(1,request.getPageSize());page.setRecords(ids.stream().map(current::get).filter(Objects::nonNull).collect(Collectors.toList()));
            Map<Long,AppVO> views=apps.getAppVOPage(page,servlet).getRecords().stream().collect(Collectors.toMap(AppVO::getId,v->v));
            Result result=new Result();TotalHits total=response.getHits().getTotalHits();
            result.setTotal(total==null?0:Math.max(0,total.value-(examined-current.size())));result.setTotalExact(total!=null && total.relation==TotalHits.Relation.EQUAL_TO && current.size()==examined);
            result.setTookMs(response.getTook().millis());
            for(int i=0;i<examined;i++) {
                SearchHit hit=hits[i];AppVO app=views.get(Long.valueOf(hit.getId()));if(app==null)continue;
                Item item=new Item();item.setApp(app);item.setMatchedIn(Arrays.asList(hit.getMatchedQueries()));
                for(String field:Arrays.asList("questionTitles","questionText")) {
                    HighlightField fragments=hit.getHighlightFields().get(field);
                    if(fragments!=null && fragments.fragments()!=null)for(Text fragment:fragments.fragments())
                        if(item.getQuestionSnippets().size()<2 && !item.getQuestionSnippets().contains(fragment.string()))item.getQuestionSnippets().add(fragment.string());
                    if(!item.getQuestionSnippets().isEmpty())break;
                }
                result.getRecords().add(item);
            }
            result.setHasMore(hits.length>request.getPageSize());
            if(result.isHasMore()) {
                SearchCursorCodec.State next=new SearchCursorCodec.State();next.setPit(pit);next.setAfter(hits[examined-1].getSortValues());next.setFingerprint(fingerprint);next.setExpiresAt(System.currentTimeMillis()+120000);
                result.setNextCursor(cursors.encode(next));
            }else store.closeSnapshot(pit);
            return result;
        }catch(BusinessException error){if(fresh)store.closeSnapshot(pit);throw error;}
        catch(Exception error){if(fresh)store.closeSnapshot(pit);log.warn("Site search failed: {}",error.getClass().getSimpleName());log.debug("Site search failure details",error);throw new BusinessException(ErrorCode.OPERATION_ERROR,"搜索服务暂不可用或搜索已过期，请重新搜索");}
    }
    public void close(String token) {if(token!=null && !token.isEmpty())store.closeSnapshot(cursors.decode(token,null,true).getPit());}
}
