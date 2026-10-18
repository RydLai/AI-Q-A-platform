package com.yupi.yudada.controller;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.common.*;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.scoringResult.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.vo.ScoringResultVO;
import com.yupi.yudada.service.*;
import org.springframework.beans.BeanUtils;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

@RestController @RequestMapping("/scoringResult")
public class ScoringResultController {
    @Resource private ScoringResultService scoringResultService;
    @Resource private UserService userService;
    @Resource private AppAccessService access;
    @Resource private ContentWriteService writes;

    @PostMapping("/add")
    public BaseResponse<Long> addScoringResult(@RequestBody ScoringResultAddRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        User user = userService.getLoginUser(request);
        access.requireEdit(body.getAppId(), user);
        ScoringResult result = new ScoringResult(); BeanUtils.copyProperties(body, result);
        result.setResultProp(JSONUtil.toJsonStr(body.getResultProp())); result.setUserId(user.getId());
        scoringResultService.validScoringResult(result, true);
        return ResultUtils.success(writes.write(result.getAppId(), user, () -> {
            ThrowUtils.throwIf(!scoringResultService.save(result), ErrorCode.OPERATION_ERROR);
            return result.getId();
        }));
    }

    @PostMapping("/edit")
    public BaseResponse<Boolean> editScoringResult(@RequestBody ScoringResultEditRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        ScoringResult result = new ScoringResult(); BeanUtils.copyProperties(body, result);
        if(body.getResultProp()!=null) result.setResultProp(JSONUtil.toJsonStr(body.getResultProp()));
        return change(result, userService.getLoginUser(request));
    }

    @PostMapping("/update") @AuthCheck(mustRole = "admin")
    public BaseResponse<Boolean> updateScoringResult(@RequestBody ScoringResultUpdateRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        ScoringResult result = new ScoringResult(); BeanUtils.copyProperties(body, result);
        if(body.getResultProp()!=null) result.setResultProp(JSONUtil.toJsonStr(body.getResultProp()));
        return change(result, userService.getLoginUser(request));
    }

    private BaseResponse<Boolean> change(ScoringResult update, User user) {
        ScoringResult old = requireResult(update.getId());
        ThrowUtils.throwIf(update.getAppId() != null && !update.getAppId().equals(old.getAppId()),
                ErrorCode.PARAMS_ERROR, "不能移动评分规则所属应用");
        update.setAppId(old.getAppId()); update.setUserId(null);
        ScoringResult effective=new ScoringResult(); BeanUtils.copyProperties(old,effective);
        org.springframework.beans.BeanWrapper source=new org.springframework.beans.BeanWrapperImpl(update);
        org.springframework.beans.BeanWrapper target=new org.springframework.beans.BeanWrapperImpl(effective);
        for(java.beans.PropertyDescriptor property:source.getPropertyDescriptors()) {
            String name=property.getName();
            if(target.isWritableProperty(name) && source.getPropertyValue(name)!=null)
                target.setPropertyValue(name,source.getPropertyValue(name));
        }
        scoringResultService.validScoringResult(effective, true);
        return ResultUtils.success(writes.write(old.getAppId(), user, () -> {
            ThrowUtils.throwIf(!scoringResultService.updateById(update), ErrorCode.OPERATION_ERROR);
            return true;
        }));
    }

    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteScoringResult(@RequestBody DeleteRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        ScoringResult old = requireResult(body.getId());
        return ResultUtils.success(writes.write(old.getAppId(), userService.getLoginUser(request), () -> {
            ThrowUtils.throwIf(!scoringResultService.removeById(old.getId()), ErrorCode.OPERATION_ERROR);
            return true;
        }));
    }

    @GetMapping("/get/vo")
    public BaseResponse<ScoringResultVO> getScoringResultVOById(long id, HttpServletRequest request) {
        ScoringResult result = requireResult(id);
        access.requireEdit(result.getAppId(), userService.getLoginUser(request));
        return ResultUtils.success(scoringResultService.getScoringResultVO(result, request));
    }

    @PostMapping("/list/page") @AuthCheck(mustRole = "admin")
    public BaseResponse<Page<ScoringResult>> listScoringResultByPage(@RequestBody ScoringResultQueryRequest query) {
        checkPage(query);
        return ResultUtils.success(scoringResultService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                scoringResultService.getQueryWrapper(query)));
    }

    @PostMapping("/list/page/vo")
    public BaseResponse<Page<ScoringResultVO>> listScoringResultVOByPage(@RequestBody ScoringResultQueryRequest query, HttpServletRequest request) {
        checkPage(query); access.requireEdit(query.getAppId(), userService.getLoginUser(request));
        return page(query, request);
    }

    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<ScoringResultVO>> listMyScoringResultVOByPage(@RequestBody ScoringResultQueryRequest query, HttpServletRequest request) {
        checkPage(query); query.setUserId(userService.getLoginUser(request).getId());
        return page(query, request);
    }
    private BaseResponse<Page<ScoringResultVO>> page(ScoringResultQueryRequest query, HttpServletRequest request) {
        Page<ScoringResult> results = scoringResultService.page(new Page<>(query.getCurrent(), query.getPageSize()),
                scoringResultService.getQueryWrapper(query));
        return ResultUtils.success(scoringResultService.getScoringResultVOPage(results, request));
    }
    private ScoringResult requireResult(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR);
        ScoringResult result = scoringResultService.getById(id);
        ThrowUtils.throwIf(result == null, ErrorCode.NOT_FOUND_ERROR); return result;
    }
    private void checkPage(ScoringResultQueryRequest query) {
        ThrowUtils.throwIf(query == null || query.getCurrent() < 1 || query.getPageSize() < 1
                || query.getPageSize() > 20, ErrorCode.PARAMS_ERROR);
    }
}
