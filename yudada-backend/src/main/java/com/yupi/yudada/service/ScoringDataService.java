package com.yupi.yudada.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.Question;
import org.springframework.stereotype.Service;
import org.apache.commons.lang3.StringUtils;
import javax.annotation.Resource;
import java.util.*;

@Service
public class ScoringDataService {
    @Resource private QuestionService questionService;

    public Question loadQuestion(Long appId) {
        // 兼容旧库中的重复题目；新增入口会阻止继续创建重复集合。
        Question question = questionService.getOne(Wrappers.<Question>lambdaQuery()
                .eq(Question::getAppId, appId).orderByDesc(Question::getCreateTime)
                .orderByDesc(Question::getId).last("LIMIT 1"));
        ThrowUtils.throwIf(question == null, ErrorCode.NOT_FOUND_ERROR, "该应用尚未设置题目");
        return question;
    }

    public List<QuestionContentDTO> questions(Question question) {
        List<QuestionContentDTO> items;
        try { items = JSONUtil.toList(question.getQuestionContent(), QuestionContentDTO.class); }
        catch (Exception e) { throw new com.yupi.yudada.exception.BusinessException(ErrorCode.PARAMS_ERROR, "题目格式错误"); }
        validateQuestions(items);
        return items;
    }

    public static void validateQuestions(List<QuestionContentDTO> items) {
        ThrowUtils.throwIf(items == null || items.isEmpty() || items.size() > 100,
                ErrorCode.PARAMS_ERROR, "题目数量须为 1 至 100");
        for (QuestionContentDTO item : items) {
            ThrowUtils.throwIf(item == null || StringUtils.isBlank(item.getTitle())
                    || item.getTitle().length() > 2048, ErrorCode.PARAMS_ERROR, "题目标题无效");
            List<QuestionContentDTO.Option> options = item.getOptions();
            ThrowUtils.throwIf(options == null || options.size() < 2 || options.size() > 26,
                    ErrorCode.PARAMS_ERROR, "每题须有 2 至 26 个选项");
            Set<String> keys = new HashSet<>();
            for (QuestionContentDTO.Option option : options) {
                ThrowUtils.throwIf(option == null || StringUtils.isBlank(option.getKey())
                        || !option.getKey().matches("[A-Z]") || !keys.add(option.getKey())
                        || StringUtils.isBlank(option.getValue()), ErrorCode.PARAMS_ERROR, "选项内容或编号无效");
                ThrowUtils.throwIf(option.getScore() != null && (option.getScore() < 0 || option.getScore() > 10000),
                        ErrorCode.PARAMS_ERROR, "选项分数超出范围");
            }
        }
    }

    public static List<QuestionContentDTO.Option> selected(List<QuestionContentDTO> questions, List<String> choices) {
        validateQuestions(questions);
        ThrowUtils.throwIf(choices == null || choices.size() != questions.size(),
                ErrorCode.PARAMS_ERROR, "答案数量必须与题目数量一致");
        List<QuestionContentDTO.Option> selected = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            String key = choices.get(i);
            QuestionContentDTO.Option match = questions.get(i).getOptions().stream()
                    .filter(option -> Objects.equals(option.getKey(), key)).findFirst().orElse(null);
            ThrowUtils.throwIf(match == null, ErrorCode.PARAMS_ERROR, "第 " + (i + 1) + " 题答案无效");
            selected.add(match);
        }
        return selected;
    }

    public static int totalScore(List<QuestionContentDTO.Option> selected) {
        return selected.stream().mapToInt(option -> option.getScore() == null ? 0 : option.getScore()).sum();
    }
}
