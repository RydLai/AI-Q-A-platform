package com.yupi.yudada.regression;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.PropertySource;
import java.io.InputStream;
import static org.junit.jupiter.api.Assertions.*;

class ConfigRegressionTest {
    @Test void allProfilesParseAndMainCredentialsUsePlaceholders() throws Exception {
        YamlPropertySourceLoader loader=new YamlPropertySourceLoader();
        for(String name:new String[]{"application.yml","application-prod.yml","application-test.yml"})
            assertFalse(loader.load(name,new ClassPathResource(name)).isEmpty());
        PropertySource<?> config=loader.load("main",new ClassPathResource("application.yml")).get(0);
        assertEquals("${DB_USER:yudada_app}",config.getProperty("spring.shardingsphere.datasource.yudada.username"));
        assertEquals("${QWEN_API_KEY:}",config.getProperty("knowledge.qwen.api-key"));
        assertEquals("${DEEPSEEK_API_KEY:}",config.getProperty("ai.chat.api-key"));
        assertEquals("${DEEPSEEK_MODEL:deepseek-flash}",config.getProperty("ai.chat.model"));
        assertEquals("${RAG_RERANK_MODEL:qwen3-rerank}",config.getProperty("knowledge.rerank.model"));
        assertEquals("${REDIS_HOST:127.0.0.1}",config.getProperty("spring.redis.host"));
        assertNull(config.getProperty("rocketmq.name-server"));
    }
    @Test void mapperXmlBindsCustomQueryToActualJavaNamespace() throws Exception {
        MybatisConfiguration config=new MybatisConfiguration();
        for(String name:new String[]{"UserMapper.xml","PostMapper.xml","PostThumbMapper.xml","PostFavourMapper.xml"}) {
            String resource="mapper/"+name;
            try(InputStream stream=new ClassPathResource(resource).getInputStream()) {
                new XMLMapperBuilder(stream,config,resource,config.getSqlFragments()).parse();
            }
        }
        assertTrue(config.hasStatement("com.yupi.yudada.mapper.PostFavourMapper.listFavourPostByPage"));
        assertFalse(config.hasStatement("com.yupi.springbootinit.mapper.PostFavourMapper.listFavourPostByPage"));
    }
}
