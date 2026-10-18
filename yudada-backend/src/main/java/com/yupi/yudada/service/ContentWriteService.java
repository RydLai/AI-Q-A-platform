package com.yupi.yudada.service;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.model.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;

@Service
public class ContentWriteService {
    @Resource private ResourceLockService locks;
    @Resource private AppAccessService access;
    @Resource private TransactionTemplate transactions;
    public <T> T write(Long appId, User user, ResourceLockService.Work<T> action) {
        return locks.withLock("app-content:" + appId, () -> transactions.execute(status -> {
            access.requireEdit(appId, user);
            try {
                T value = action.run();
                access.markChanged(appId, user);
                return value;
            } catch (BusinessException e) { throw e; }
            catch (Exception e) { throw new BusinessException(ErrorCode.OPERATION_ERROR, "内容保存失败"); }
        }));
    }
}
