package com.yupi.yudada.regression;
import com.yupi.yudada.service.*;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.test.util.ReflectionTestUtils;
import javax.sql.DataSource;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class ExamTransactionRegressionTest {
 @Configuration @EnableTransactionManagement static class TxConfig {
   @Bean DataSource dataSource(){return new DriverManagerDataSource("jdbc:h2:mem:examrollback;DB_CLOSE_DELAY=-1","sa","");}
   @Bean PlatformTransactionManager transactionManager(DataSource ds){return new DataSourceTransactionManager(ds);}
   @Bean JdbcTemplate jdbc(DataSource ds){return new JdbcTemplate(ds);}
   @Bean AppService apps(){return mock(AppService.class);}
   @Bean QuestionService questions(){return mock(QuestionService.class);}
   @Bean ScoringResultService results(){return mock(ScoringResultService.class);}
   @Bean ExamPersistenceService persistence(){return new ExamPersistenceService();}
 }
 AnnotationConfigApplicationContext context;JdbcTemplate db;ExamPersistenceService service;AppService apps;QuestionService questions;ScoringResultService results;
 @BeforeEach void init(){context=new AnnotationConfigApplicationContext(TxConfig.class);db=context.getBean(JdbcTemplate.class);service=context.getBean(ExamPersistenceService.class);apps=context.getBean(AppService.class);questions=context.getBean(QuestionService.class);results=context.getBean(ScoringResultService.class);
   db.execute("DROP TABLE IF EXISTS writes");db.execute("CREATE TABLE writes(kind VARCHAR(20),id BIGINT)");
   when(apps.save(any(App.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('app',?)",((App)i.getArgument(0)).getId());return true;});
   when(questions.save(any(Question.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('question',?)",((Question)i.getArgument(0)).getAppId());return true;});
   when(results.save(any(ScoringResult.class))).thenAnswer(i->{db.update("INSERT INTO writes VALUES ('rule',?)",((ScoringResult)i.getArgument(0)).getResultScoreRange());return true;});
 }
 @AfterEach void close(){context.close();}
 ExamDraftService.Draft draft(){ExamDraftService.Draft d=new ExamDraftService.Draft();d.setAppId(123L);d.setUserId(1L);d.setQuestions(Fixtures.questions());return d;}
 int count(){return db.queryForObject("SELECT COUNT(*) FROM writes",Integer.class);}
 @Test void failedQuestionSaveRollsBackApp(){when(questions.save(any(Question.class))).thenReturn(false);assertThrows(BusinessException.class,()->service.save(draft(),Fixtures.user(1),"试卷","描述",0,0));assertEquals(0,count());}
 @Test void failedRuleSaveRollsBackAppAndQuestions(){when(results.save(any(ScoringResult.class))).thenReturn(false);assertThrows(BusinessException.class,()->service.save(draft(),Fixtures.user(1),"试卷","描述",0,0));assertEquals(0,count());}
 @Test void successfulSaveCreatesQuestionsAndUsableRules(){assertEquals(123L,service.save(draft(),Fixtures.user(1),"试卷","描述",0,0));assertEquals(4,count());assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM writes WHERE kind='rule' AND id=0",Integer.class));}
 @Test void repeatedSaveReturnsSameAppWithoutNewWrites(){App a=Fixtures.app();a.setId(123L);when(apps.getById(123L)).thenReturn(a);assertEquals(123L,service.save(draft(),Fixtures.user(1),"试卷","描述",0,0));assertEquals(0,count());}
 @Test void optionalDescriptionReceivesUsableDefault(){service.save(draft(),Fixtures.user(1),"试卷",null,0,0);verify(apps).save(argThat(a->a.getAppDesc()!=null&&!a.getAppDesc().trim().isEmpty()));}
}
