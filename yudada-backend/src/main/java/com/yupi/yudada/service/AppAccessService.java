package com.yupi.yudada.service;

import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.entity.App;
import com.yupi.yudada.model.entity.User;
import com.yupi.yudada.model.enums.ReviewStatusEnum;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.Objects;

@Service
public class AppAccessService {
    @Resource private AppService appService;
    @Resource private UserService userService;

    public App requireApp(Long appId) {
        ThrowUtils.throwIf(appId == null || appId <= 0, ErrorCode.PARAMS_ERROR, "appId 非法");
        App app = appService.getById(appId);
        ThrowUtils.throwIf(app == null, ErrorCode.NOT_FOUND_ERROR, "应用不存在");
        return app;
    }

    public boolean canManage(App app, User user) {
        return user != null && (userService.isAdmin(user) || Objects.equals(app.getUserId(), user.getId()));
    }

    public App requireEdit(Long appId, User user) {
        App app = requireApp(appId);
        ThrowUtils.throwIf(!canManage(app, user), ErrorCode.NO_AUTH_ERROR, "仅应用作者或管理员可操作");
        return app;
    }

    public App requireRead(Long appId, HttpServletRequest request) {
        return requireRead(appId, userService.getLoginUserPermitNull(request));
    }

    public App requireRead(Long appId, User user) {
        App app = requireApp(appId);
        ThrowUtils.throwIf(!Objects.equals(app.getReviewStatus(), ReviewStatusEnum.PASS.getValue())
                && !canManage(app, user), ErrorCode.NO_AUTH_ERROR, "应用尚未通过审核");
        return app;
    }

    public void markChanged(Long appId, User user) {
        if (!userService.isAdmin(user)) {
            App update = new App();
            update.setId(appId);
            update.setReviewStatus(ReviewStatusEnum.REVIEWING.getValue());
            ThrowUtils.throwIf(!appService.updateById(update), ErrorCode.OPERATION_ERROR);
        }
    }
}
