package com.yupi.yudada.service;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.yudada.model.dto.es.QuestionEsDTO;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.Question;
import org.springframework.stereotype.Service;
import org.springframework.data.elasticsearch.core.ElasticsearchRestTemplate;
import org.springframework.data.elasticsearch.core.query.NativeSearchQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import javax.annotation.Resource;
@Service
public class QuestionIndexService {
    @Resource private QuestionService questions;
    @Resource private ElasticsearchRestTemplate template;
    @Resource private ResourceLockService locks;
    public static QuestionEsDTO convert(Question q) {
        QuestionEsDTO dto = new QuestionEsDTO(); dto.setId(q.getId()); dto.setAppId(q.getAppId());
        dto.setUserId(q.getUserId()); dto.setUpdateTime(q.getUpdateTime()); dto.setIsDelete(q.getIsDelete());
        StringBuilder text = new StringBuilder();
        // 索引只放题干和选项文本，绝不降级存储带有答案的原始 JSON。
        for (QuestionContentDTO item : JSONUtil.toList(q.getQuestionContent(), QuestionContentDTO.class)) {
            text.append(item.getTitle()).append(' ');
            if (item.getOptions()!=null) for (QuestionContentDTO.Option option : item.getOptions()) text.append(option.getValue()).append(' ');
        }
        dto.setContent(text.toString().trim()); return dto;
    }
    public long rebuild() {
        return locks.withLock("question-index", () -> {
            if (!template.indexOps(QuestionEsDTO.class).exists()) {
                template.indexOps(QuestionEsDTO.class).createWithMapping();
            }
            template.delete(new NativeSearchQueryBuilder().withQuery(QueryBuilders.matchAllQuery()).build(), QuestionEsDTO.class);
            long count=0; int page=1;
            while(true) {
                Page<Question> batch=questions.lambdaQuery().orderByAsc(Question::getId).page(new Page<>(page++,200));
                for(Question q:batch.getRecords()) {template.save(convert(q));count++;}
                if(batch.getRecords().size()<200) break;
            }
            template.indexOps(QuestionEsDTO.class).refresh(); return count;
        });
    }
}
