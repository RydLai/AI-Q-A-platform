package com.yupi.yudada.service;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.Source;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;
@Service @Slf4j
public class KnowledgeReranker {
    @Resource private QwenRerankClient client;
    @Value("${knowledge.rerank.enabled:true}") private boolean enabled=true;
    public List<Source> select(String question,List<Source> candidates,int limit) {
        List<Source> ordered=candidates;
        if(enabled && candidates.size()>1) {
            try {ordered=client.rerank(question,candidates.stream().map(Source::getText).collect(Collectors.toList()))
                    .stream().map(candidates::get).collect(Collectors.toList());}
            catch(Exception error){limit=Math.max(5,limit);log.warn("Knowledge rerank unavailable; using authorized vector candidates");}
        }
        if(!enabled)limit=Math.max(5,limit);
        List<Source> result=new ArrayList<>(ordered.subList(0,Math.min(limit,ordered.size())));
        for(int i=0;i<result.size();i++)result.get(i).setNumber(i+1);return result;
    }
}
