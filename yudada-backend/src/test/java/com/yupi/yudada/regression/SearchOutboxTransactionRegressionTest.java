package com.yupi.yudada.regression;

import com.yupi.yudada.mapper.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.*;
import com.yupi.yudada.service.impl.*;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.test.util.ReflectionTestUtils;
import javax.sql.DataSource;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class SearchOutboxTransactionRegressionTest {
 @Configuration @EnableTransactionManagement(proxyTargetClass=true) static class Config {
   @Bean DataSource dataSource(){return new DriverManagerDataSource("jdbc:h2:mem:search_tx;DB_CLOSE_DELAY=-1","sa","");}
   @Bean PlatformTransactionManager transactionManager(DataSource ds){return new DataSourceTransactionManager(ds);}
   @Bean JdbcTemplate jdbc(DataSource ds){return new JdbcTemplate(ds);}
   @Bean AppMapper appMapper(){return mock(AppMapper.class);}
   @Bean QuestionMapper questionMapper(){return mock(QuestionMapper.class);}
   @Bean UserService userService(){return mock(UserService.class);}
   @Bean AppAccessService access(){return mock(AppAccessService.class);}
   @Bean SearchTaskMapper taskMapper(){return mock(SearchTaskMapper.class);}
   @Bean SearchTaskQueue queue(){return new SearchTaskQueue();}
   @Bean AppService apps(AppMapper m){AppServiceImpl s=new AppServiceImpl();ReflectionTestUtils.setField(s,"baseMapper",m);return s;}
   @Bean QuestionService questions(QuestionMapper m){QuestionServiceImpl s=new QuestionServiceImpl();ReflectionTestUtils.setField(s,"baseMapper",m);return s;}
 }
 AnnotationConfigApplicationContext context;JdbcTemplate db;AppService apps;QuestionService questions;SearchTaskMapper tasks;QuestionMapper questionMapper;
 @BeforeEach void init(){
   TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(),"search-tx-app"),App.class);
   TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(),"search-tx-question"),Question.class);
   context=new AnnotationConfigApplicationContext(Config.class);db=context.getBean(JdbcTemplate.class);apps=context.getBean(AppService.class);questions=context.getBean(QuestionService.class);tasks=context.getBean(SearchTaskMapper.class);questionMapper=context.getBean(QuestionMapper.class);AppMapper mapper=context.getBean(AppMapper.class);
   db.execute("DROP TABLE IF EXISTS writes");db.execute("DROP TABLE IF EXISTS outbox");db.execute("CREATE TABLE writes(kind VARCHAR(20),id BIGINT)");db.execute("CREATE TABLE outbox(appId BIGINT)");
   when(mapper.insert(any(App.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('app',?)",((App)i.getArgument(0)).getId());return 1;});
   when(mapper.updateById(any(App.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('app-update',?)",((App)i.getArgument(0)).getId());return 1;});
   when(mapper.deleteById(any(java.io.Serializable.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('app-delete',?)",(Object)i.getArgument(0));return 1;});
   when(questionMapper.insert(any(Question.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('question',?)",((Question)i.getArgument(0)).getAppId());return 1;});
   when(questionMapper.updateById(any(Question.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('question-update',?)",((Question)i.getArgument(0)).getAppId());return 1;});
   when(questionMapper.deleteById(any(java.io.Serializable.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('question-delete',?)",(Object)i.getArgument(0));return 1;});
   doAnswer(i->{db.update("INSERT INTO outbox VALUES (?)",(Object)i.getArgument(0));return null;}).when(tasks).touch(anyLong());
 }
 @AfterEach void close(){context.close();}
 int count(String table){return db.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class);}
 @Test void successfulAppAndQuestionWritesCommitTasksTogether(){App a=Fixtures.app();Question q=new Question();q.setAppId(a.getId());q.setId(1L);assertTrue(apps.save(a));assertTrue(questions.save(q));assertEquals(2,count("writes"));assertEquals(2,count("outbox"));}
 @Test void taskFailureRollsBackAppAndQuestionWrites(){doThrow(new IllegalStateException("task insert failed")).when(tasks).touch(anyLong());App a=Fixtures.app();assertThrows(Exception.class,()->apps.save(a));Question q=new Question();q.setAppId(10L);assertThrows(Exception.class,()->questions.save(q));assertEquals(0,count("writes"));assertEquals(0,count("outbox"));}
 @Test void reviewChangesAndDeletesEnqueueCurrentApp(){App a=Fixtures.app();a.setReviewStatus(0);apps.updateById(a);apps.removeById(10L);assertEquals(2,count("outbox"));verify(tasks,times(2)).touch(10L);}
 @Test void questionMoveAndDeleteEnqueueBothOldAndNewApps(){Question before=new Question();before.setId(1L);before.setAppId(10L);when(questionMapper.selectById(1L)).thenReturn(before);Question update=new Question();update.setId(1L);update.setAppId(20L);questions.updateById(update);questions.removeById(1L);verify(tasks,times(2)).touch(10L);verify(tasks).touch(20L);assertEquals(3,count("outbox"));}
}
