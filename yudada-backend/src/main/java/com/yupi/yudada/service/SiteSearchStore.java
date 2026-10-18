package com.yupi.yudada.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yudada.model.dto.search.SearchModels.Document;
import org.elasticsearch.action.admin.indices.alias.IndicesAliasesRequest;
import org.elasticsearch.action.admin.indices.alias.get.GetAliasesRequest;
import org.elasticsearch.action.admin.indices.delete.DeleteIndexRequest;
import org.elasticsearch.action.bulk.*;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.search.*;
import org.elasticsearch.client.*;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.core.TimeValue;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.xcontent.XContentType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class SiteSearchStore {
    @Resource private RestHighLevelClient client;
    @Value("${search.alias:site_app_search}") private String alias="site_app_search";
    private final ObjectMapper mapper=new ObjectMapper();
    public String alias(){return alias;}
    public boolean ready()throws IOException {return client.indices().existsAlias(new GetAliasesRequest(alias),RequestOptions.DEFAULT);}
    public String createGeneration()throws IOException {
        if(!alias.matches("[a-z][a-z0-9_]{1,60}"))throw new IllegalArgumentException("Invalid search alias");
        String name=alias+"_v1_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,8);
        String mapping;
        try(InputStream input=getClass().getResourceAsStream("/search-index.json");ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            if(input==null)throw new IOException("Missing mapping");byte[] buffer=new byte[4096];int n;
            while((n=input.read(buffer))!=-1)bytes.write(buffer,0,n);mapping=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
        }
        client.indices().create(new CreateIndexRequest(name).source(mapping,XContentType.JSON),RequestOptions.DEFAULT);return name;
    }
    public Set<Long> write(String index,Map<Long,Document> documents)throws IOException {
        if(documents.isEmpty())return Collections.emptySet();BulkRequest request=new BulkRequest();
        for(Map.Entry<Long,Document> entry:documents.entrySet()) {
            if(entry.getValue()==null)request.add(new DeleteRequest(index,entry.getKey().toString()));
            else request.add(new IndexRequest(index).id(entry.getKey().toString()).source(mapper.writeValueAsString(entry.getValue()),XContentType.JSON));
        }
        Set<Long> success=new HashSet<>();
        for(BulkItemResponse item:client.bulk(request,RequestOptions.DEFAULT).getItems())if(!item.isFailed())success.add(Long.valueOf(item.getId()));
        return success;
    }
    public void publish(String index)throws IOException {
        client.indices().refresh(new org.elasticsearch.action.admin.indices.refresh.RefreshRequest(index),RequestOptions.DEFAULT);
        IndicesAliasesRequest request=new IndicesAliasesRequest();
        if(ready())for(String old:client.indices().getAlias(new GetAliasesRequest(alias),RequestOptions.DEFAULT).getAliases().keySet())
            request.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.REMOVE).index(old).alias(alias));
        request.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.ADD).index(index).alias(alias).writeIndex(true));
        client.indices().updateAliases(request,RequestOptions.DEFAULT);
    }
    public void discardGeneration(String name)throws IOException {
        if(!name.startsWith(alias+"_v1_"))throw new IllegalArgumentException("Unexpected index");
        if(ready() && client.indices().getAlias(new GetAliasesRequest(alias),RequestOptions.DEFAULT).getAliases().containsKey(name))return;
        client.indices().delete(new DeleteIndexRequest(name),RequestOptions.DEFAULT);
    }
    public void cleanupOldGenerations()throws IOException {
        if(!ready())return;Set<String> live=client.indices().getAlias(new GetAliasesRequest(alias),RequestOptions.DEFAULT).getAliases().keySet();
        for(String index:client.indices().get(new GetIndexRequest(alias+"_v1_*"),RequestOptions.DEFAULT).getIndices()) {
            String suffix=index.substring((alias+"_v1_").length());String stamp=suffix.split("_")[0];
            if(!live.contains(index) && stamp.matches("[0-9]+") && System.currentTimeMillis()-Long.parseLong(stamp)>15*60*1000L)discardGeneration(index);
        }
    }
    public String openSnapshot()throws IOException {
        return client.openPointInTime(new OpenPointInTimeRequest(alias).keepAlive(TimeValue.timeValueMinutes(2)),RequestOptions.DEFAULT).getPointInTimeId();
    }
    public SearchResponse search(SearchSourceBuilder source)throws IOException {
        return client.search(new SearchRequest().source(source).allowPartialSearchResults(false),RequestOptions.DEFAULT);
    }
    public void closeSnapshot(String id) {
        if(id==null)return;try{client.closePointInTime(new ClosePointInTimeRequest(id),RequestOptions.DEFAULT);}catch(Exception ignored){/* expires after 2 minutes */}
    }
}
