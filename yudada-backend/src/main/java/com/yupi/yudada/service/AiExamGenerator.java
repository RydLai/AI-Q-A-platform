package com.yupi.yudada.service;
import dev.langchain4j.service.*;
public interface AiExamGenerator {
    @SystemMessage("你是专业的出题与编辑助手。严格基于本次用户提供的文档或题目操作，"
            + "按用户要求返回 JSON 对象或数组，不输出 Markdown。选择题必须包含题干和选项，"
            + "选项编号唯一且连续，每道题只有一个正确选项 score=1，其余 score=0。")
    String generateQuestions(@UserMessage String documentContent);
}
