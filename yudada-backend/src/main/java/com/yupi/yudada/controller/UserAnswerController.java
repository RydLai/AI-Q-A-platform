package com.yupi.yudada.controller;
import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.common.*;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.userAnswer.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.vo.UserAnswerVO;
import com.yupi.yudada.service.*;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

@RestController @RequestMapping("/userAnswer")
public class UserAnswerController {
    @Resource private UserAnswerService userAnswerService;
    @Resource private UserService userService;
    @Resource private AnswerSubmissionService submissions;

    @PostMapping("/add")
    public BaseResponse<Long> addUserAnswer(@RequestBody UserAnswerAddRequest body, HttpServletRequest request) {
        return ResultUtils.success(submissions.submit(body, userService.getLoginUser(request)));
    }

    @PostMapping("/edit")
    public BaseResponse<Boolean> editUserAnswer(@RequestBody UserAnswerEditRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(submissions.edit(body.getId(), body.getAppId(), body.getChoices(), userService.getLoginUser(request)));
    }

    @PostMapping("/update") @AuthCheck(mustRole = "admin")
    public BaseResponse<Boolean> updateUserAnswer(@RequestBody UserAnswerUpdateRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(submissions.edit(body.getId(), body.getAppId(), body.getChoices(), userService.getLoginUser(request)));
    }

    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteUserAnswer(@RequestBody DeleteRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(submissions.delete(body.getId(),userService.getLoginUser(request)));
    }

    @GetMapping("/get/vo")
    public BaseResponse<UserAnswerVO> getUserAnswerVOById(long id, HttpServletRequest request) {
        User user = userService.getLoginUser(request);
        UserAnswer answer = requireAnswer(id); submissions.requireOwner(answer, user);
        return ResultUtils.success(userAnswerService.getUserAnswerVO(answer, request));
    }

    @PostMapping("/list/page") @AuthCheck(mustRole = "admin")
    public BaseResponse<Page<UserAnswer>> listUserAnswerByPage(@RequestBody UserAnswerQueryRequest query) {
        checkPage(query);
        return ResultUtils.success(userAnswerService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                userAnswerService.getQueryWrapper(query)));
    }

    @PostMapping("/list/page/vo")
    public BaseResponse<Page<UserAnswerVO>> listUserAnswerVOByPage(@RequestBody UserAnswerQueryRequest query, HttpServletRequest request) {
        checkPage(query);
        User user = userService.getLoginUser(request);
        if (!userService.isAdmin(user)) query.setUserId(user.getId());
        return page(query, request);
    }

    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<UserAnswerVO>> listMyUserAnswerVOByPage(@RequestBody UserAnswerQueryRequest query, HttpServletRequest request) {
        checkPage(query); query.setUserId(userService.getLoginUser(request).getId());
        return page(query, request);
    }

    @GetMapping("/generate/id") @AuthCheck
    public BaseResponse<Long> generateUserAnswerId() { return ResultUtils.success(IdUtil.getSnowflakeNextId()); }

    private BaseResponse<Page<UserAnswerVO>> page(UserAnswerQueryRequest query, HttpServletRequest request) {
        Page<UserAnswer> page = userAnswerService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                userAnswerService.getQueryWrapper(query));
        return ResultUtils.success(userAnswerService.getUserAnswerVOPage(page, request));
    }
    private UserAnswer requireAnswer(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR);
        UserAnswer answer = userAnswerService.getById(id);
        ThrowUtils.throwIf(answer == null, ErrorCode.NOT_FOUND_ERROR); return answer;
    }
    private void checkPage(UserAnswerQueryRequest query) {
        ThrowUtils.throwIf(query == null || query.getCurrent() < 1 || query.getPageSize() < 1
                || query.getPageSize() > 20, ErrorCode.PARAMS_ERROR);
    }
}
