package com.yupi.yudada.service;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.*;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import org.springframework.stereotype.Component;
import java.util.*;

/** Strict syntax + types + business rules + source checks. Never strips fences or fixes scores. */
@Component
public class QuestionJsonValidator {
    private final ObjectMapper mapper=new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private void require(boolean condition,String message) {if(!condition)throw new BusinessException(ErrorCode.OPERATION_ERROR,message);}
    private void fields(JsonNode node,String... allowed) {
        require(node.isObject(),"题目 JSON 对象类型错误");Set<String> actual=new HashSet<>();node.fieldNames().forEachRemaining(actual::add);
        require(actual.equals(new HashSet<>(Arrays.asList(allowed))),"题目 JSON 字段缺失或包含未定义字段");
    }
    private String text(JsonNode node,int limit) {
        require(node!=null && node.isTextual() && !node.textValue().trim().isEmpty() && node.textValue().length()<=limit,"题目文本字段无效");return node.textValue();
    }
    public QuestionsResult parse(String raw,List<Source> sources,int count) {
        try {
            require(raw!=null && raw.length()<=100000,"题目 JSON 为空或过长");JsonNode root=mapper.readTree(raw);
            fields(root,"grounded","questions");require(root.path("grounded").isBoolean(),"grounded 必须为布尔类型");
            JsonNode items=root.path("questions");require(items.isArray(),"questions 必须为数组");QuestionsResult result=new QuestionsResult();
            if(!root.get("grounded").booleanValue()) {require(items.isEmpty(),"无资料依据时题目必须为空");result.setMessage("资料不足，无法生成所需题目，请补充资料或减少题数。");return result;}
            require(items.size()==count,"返回题目数量与要求不一致");Set<String> titles=new HashSet<>(),knowledgePoints=new HashSet<>();Set<Integer> used=new HashSet<>();
            for(JsonNode item:items) {
                fields(item,"title","options","citations","evidence");GroundedQuestion question=new GroundedQuestion();
                String title=text(item.get("title"),2048);require(titles.add(title.replaceAll("\\s+","")),"题目重复");question.setTitle(title);
                JsonNode options=item.get("options");require(options.isArray() && options.size()==4,"每题必须有四个选项");
                List<QuestionContentDTO.Option> values=new ArrayList<>();Set<String> unique=new HashSet<>();int correct=0;String answer=null;
                for(int i=0;i<options.size();i++) {
                    JsonNode option=options.get(i);fields(option,"key","value","score");String k=text(option.get("key"),1),v=text(option.get("value"),1000);
                    require(k.equals(String.valueOf((char)('A'+i))) && unique.add(v.trim()),"选项编号必须连续且内容不可重复");
                    JsonNode score=option.get("score");require(score.isIntegralNumber() && score.canConvertToInt() && (score.intValue()==0 || score.intValue()==1),"选项分数必须为整数 0 或 1");
                    if(score.intValue()==1){correct++;answer=v;}
                    QuestionContentDTO.Option dto=new QuestionContentDTO.Option();dto.setKey(k);dto.setValue(v);dto.setScore(score.intValue());values.add(dto);
                }
                require(correct==1,"每题必须恰有一个正确答案");question.setOptions(values);
                String evidence=text(item.get("evidence"),2000);require(evidence.contains(answer),"正确选项必须逐字来自证据原文，不可改写或增加前缀");
                JsonNode citations=item.get("citations");require(citations.isArray() && !citations.isEmpty(),"题目必须带出处编号");
                List<Integer> numbers=new ArrayList<>();Set<Integer> seen=new HashSet<>();
                for(JsonNode number:citations) {
                    require(number.isIntegralNumber() && number.canConvertToInt(),"引用编号必须为整数");int n=number.intValue();
                    require(seen.add(n) && sources.stream().anyMatch(s->s.getNumber()==n),"引用编号无效或重复");numbers.add(n);
                }
                require(sources.stream().anyMatch(s->numbers.contains(s.getNumber()) && s.getText().contains(evidence)),"证据必须逐字来自引用资料");
                require(knowledgePoints.add(evidence.replaceAll("\\s+","")+"|"+answer),"同一证据和答案不得重复出题");
                question.setCitations(numbers);question.setEvidence(evidence);result.getQuestions().add(question);used.addAll(numbers);
            }
            result.setGrounded(true);result.setMessage("题目已通过结构、答案和出处校验");
            for(Source source:sources)if(used.contains(source.getNumber()))result.getSources().add(source);return result;
        }catch(BusinessException error){throw error;}
        catch(Exception error){throw new BusinessException(ErrorCode.OPERATION_ERROR,"题目 JSON 语法或字段类型无效");}
    }
}
