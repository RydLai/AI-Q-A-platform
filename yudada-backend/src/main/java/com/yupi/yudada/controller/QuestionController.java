package com.yupi.yudada.controller;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.common.*;
import com.yupi.yudada.exception.*;
import com.yupi.yudada.model.dto.question.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.vo.QuestionVO;
import com.yupi.yudada.service.*;
import com.yupi.yudada.manager.AiManager;
import com.yupi.yudada.utils.AiJsonUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.List;

@RestController
@RequestMapping("/question")
public class QuestionController {
    @Resource private QuestionService questionService;
    @Resource private UserService userService;
    @Resource private AppAccessService access;
    @Resource private ContentWriteService writes;
    @Resource private AiManager aiManager;
    @Resource private AiRequestLimiter limiter;

    @PostMapping("/add")
    public BaseResponse<Long> addQuestion(@RequestBody QuestionAddRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        User user = userService.getLoginUser(request);
        access.requireEdit(body.getAppId(), user);
        ScoringDataService.validateQuestions(body.getQuestionContent());
        return ResultUtils.success(writes.write(body.getAppId(), user, () -> {
            long count = questionService.count(Wrappers.<Question>lambdaQuery().eq(Question::getAppId, body.getAppId()));
            ThrowUtils.throwIf(count > 0, ErrorCode.PARAMS_ERROR, "该应用已设置题目，请编辑现有题目");
            Question question = new Question();
            question.setAppId(body.getAppId()); question.setUserId(user.getId());
            question.setQuestionContent(JSONUtil.toJsonStr(body.getQuestionContent()));
            ThrowUtils.throwIf(!questionService.save(question), ErrorCode.OPERATION_ERROR);
            return question.getId();
        }));
    }

    @PostMapping("/edit")
    public BaseResponse<Boolean> editQuestion(@RequestBody QuestionEditRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return change(body.getId(), body.getAppId(), body.getQuestionContent(), userService.getLoginUser(request));
    }

    @PostMapping("/update") @AuthCheck(mustRole = "admin")
    public BaseResponse<Boolean> updateQuestion(@RequestBody QuestionUpdateRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return change(body.getId(), body.getAppId(), body.getQuestionContent(), userService.getLoginUser(request));
    }

    private BaseResponse<Boolean> change(Long id, Long appId, List<QuestionContentDTO> content, User user) {
        Question old = requireQuestion(id);
        ThrowUtils.throwIf(appId != null && !appId.equals(old.getAppId()), ErrorCode.PARAMS_ERROR, "不能移动题目所属应用");
        ScoringDataService.validateQuestions(content);
        return ResultUtils.success(writes.write(old.getAppId(), user, () -> {
            Question update = new Question(); update.setId(id);
            update.setQuestionContent(JSONUtil.toJsonStr(content));
            ThrowUtils.throwIf(!questionService.updateById(update), ErrorCode.OPERATION_ERROR);
            return true;
        }));
    }

    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteQuestion(@RequestBody DeleteRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        Question old = requireQuestion(body.getId());
        return ResultUtils.success(writes.write(old.getAppId(), userService.getLoginUser(request), () -> {
            ThrowUtils.throwIf(!questionService.removeById(old.getId()), ErrorCode.OPERATION_ERROR);
            return true;
        }));
    }

    @GetMapping("/get/vo")
    public BaseResponse<QuestionVO> getQuestionVOById(long id, HttpServletRequest request) {
        Question question = requireQuestion(id); access.requireRead(question.getAppId(), request);
        return ResultUtils.success(questionService.getQuestionVO(question, request));
    }

    @PostMapping("/list/page") @AuthCheck(mustRole = "admin")
    public BaseResponse<Page<Question>> listQuestionByPage(@RequestBody QuestionQueryRequest query) {
        checkPage(query);
        return ResultUtils.success(questionService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                questionService.getQueryWrapper(query)));
    }

    @PostMapping("/list/page/vo")
    public BaseResponse<Page<QuestionVO>> listQuestionVOByPage(@RequestBody QuestionQueryRequest query, HttpServletRequest request) {
        checkPage(query); access.requireRead(query.getAppId(), request);
        Page<Question> page = questionService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                questionService.getQueryWrapper(query));
        return ResultUtils.success(questionService.getQuestionVOPage(page, request));
    }

    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<QuestionVO>> listMyQuestionVOByPage(@RequestBody QuestionQueryRequest query, HttpServletRequest request) {
        checkPage(query); query.setUserId(userService.getLoginUser(request).getId());
        Page<Question> page = questionService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                questionService.getQueryWrapper(query));
        return ResultUtils.success(questionService.getQuestionVOPage(page, request));
    }

    @PostMapping("/ai_generate")
    public BaseResponse<List<QuestionContentDTO>> aiGenerateQuestion(@RequestBody AiGenerateQuestionRequest body, HttpServletRequest request) {
        return ResultUtils.success(generate(body, request));
    }

    @GetMapping("/ai_generate/sse")
    public SseEmitter aiGenerateQuestionSSE(AiGenerateQuestionRequest body, HttpServletRequest request) {
        // 明确为“生成后逐题推送”，不伪称模型 token 流式生成。
        List<QuestionContentDTO> questions = generate(body, request);
        SseEmitter emitter = new SseEmitter(60000L);
        try {
            for (QuestionContentDTO question : questions) emitter.send(SseEmitter.event().name("message").data(JSONUtil.toJsonStr(question)));
            emitter.send(SseEmitter.event().name("done").data("ok"));
            emitter.complete();
        } catch (Exception e) { emitter.completeWithError(e); }
        return emitter;
    }

    private List<QuestionContentDTO> generate(AiGenerateQuestionRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null || body.getQuestionNumber() < 1 || body.getQuestionNumber() > 100
                || body.getOptionNumber() < 2 || body.getOptionNumber() > 26, ErrorCode.PARAMS_ERROR, "出题数量无效");
        User user = userService.getLoginUser(request);
        App app = access.requireEdit(body.getAppId(), user);
        limiter.acquire(user.getId());
        String prompt = "应用：" + app.getAppName() + "\n描述：" + app.getAppDesc()
                + "\n应用类型：" + app.getAppType() + "\n题目数：" + body.getQuestionNumber() + "\n每题选项数：" + body.getOptionNumber();
        String result = aiManager.doSyncUnstableRequest(
                "根据应用信息出选择题，返回 JSON 数组 [{\"title\":\"题干\",\"options\":[{\"key\":\"A\",\"value\":\"选项\",\"score\":1,\"result\":\"属性\"}]}]。"
                        + "key 从 A 开始且唯一；得分类提供选项分数，测评类提供属性。不输出 Markdown。", prompt);
        List<QuestionContentDTO> questions = JSONUtil.toList(AiJsonUtils.extract(result, true), QuestionContentDTO.class);
        ScoringDataService.validateQuestions(questions);
        ThrowUtils.throwIf(questions.size() != body.getQuestionNumber()
                || questions.stream().anyMatch(q -> q.getOptions().size() != body.getOptionNumber()),
                ErrorCode.OPERATION_ERROR, "AI 返回的题目或选项数量不符，请重试");
        return questions;
    }

    private Question requireQuestion(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR);
        Question question = questionService.getById(id);
        ThrowUtils.throwIf(question == null, ErrorCode.NOT_FOUND_ERROR);
        return question;
    }
    private void checkPage(QuestionQueryRequest query) {
        ThrowUtils.throwIf(query == null || query.getCurrent() < 1 || query.getPageSize() < 1
                || query.getPageSize() > 20, ErrorCode.PARAMS_ERROR);
    }
}
