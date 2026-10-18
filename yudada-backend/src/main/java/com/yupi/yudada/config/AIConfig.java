package com.yupi.yudada.config;

import com.yupi.yudada.service.AiExamGenerator;
import com.yupi.yudada.service.DeepSeekClient;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.service.AiServices;
import com.github.benmanes.caffeine.cache.*;
import javax.annotation.Resource;
import org.springframework.context.annotation.*;

@Configuration
public class AIConfig {
    @Resource private DeepSeekClient client;
    private final Cache<Double, ChatLanguageModel> models = Caffeine.newBuilder().maximumSize(16).build();

    public ChatLanguageModel model(double temperature) {
        if (!Double.isFinite(temperature) || temperature < 0 || temperature > 1) throw new IllegalArgumentException("temperature 须为 0 至 1");
        return models.get(temperature, value -> messages -> client.chat(messages,value));
    }
    public void requireConfigured(){client.requireConfigured();}

    @Bean public ChatLanguageModel chatLanguageModel() { return messages -> model(0.7).generate(messages); }

    @Bean public AiExamGenerator aiExamGenerator(ChatLanguageModel chatLanguageModel) {
        // 生成和修改均已带上完整输入，不保留跨请求对话记忆。
        return AiServices.builder(AiExamGenerator.class).chatLanguageModel(chatLanguageModel).build();
    }
}
