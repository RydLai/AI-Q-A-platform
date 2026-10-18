package com.yupi.yudada.manager;
import com.yupi.yudada.config.AIConfig;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.output.Response;
import org.springframework.stereotype.Component;
import javax.annotation.Resource;
import java.util.Arrays;

@Component
public class AiManager {
    @Resource private AIConfig aiConfig;
    public void requireConfigured(){aiConfig.requireConfigured();}
    public String doSyncUnstableRequest(String system, String user) { return doRequest(system, user, 0.99f); }
    public String doSyncStableRequest(String system, String user) { return doRequest(system, user, 0.05f); }
    public String doSyncRequest(String system, String user, Float temperature) { return doRequest(system, user, temperature); }
    public String doRequest(String system, String user, Float temperature) {
        try {
            Response<AiMessage> response = aiConfig.model(temperature == null ? 0.7 : temperature.doubleValue())
                    .generate(Arrays.asList(SystemMessage.from(system), UserMessage.from(user)));
            if (response == null || response.content() == null) throw new IllegalStateException();
            return response.content().text();
        } catch (BusinessException e) { throw e; }
        catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "AI 服务暂时不可用，请稍后重试");
        }
    }
}
