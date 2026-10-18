package com.yupi.yudada.regression;
import com.yupi.yudada.model.dto.question.QuestionContentDTO;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.service.ResourceLockService;
import java.util.*;
public final class Fixtures {
  public static List<QuestionContentDTO> questions() {
    return Arrays.asList(question("第一题",1,0,"X","Y"),question("第二题",0,1,"Y","X"));
  }
  public static QuestionContentDTO question(String title,int a,int b,String x,String y) {
    QuestionContentDTO q=new QuestionContentDTO();q.setTitle(title);
    QuestionContentDTO.Option first=new QuestionContentDTO.Option();first.setKey("A");first.setValue("选项一");first.setScore(a);first.setResult(x);
    QuestionContentDTO.Option second=new QuestionContentDTO.Option();second.setKey("B");second.setValue("选项二");second.setScore(b);second.setResult(y);
    q.setOptions(Arrays.asList(first,second));return q;
  }
  public static User user(long id) {User u=new User();u.setId(id);u.setUserRole("user");return u;}
  public static App app() {App a=new App();a.setId(10L);a.setUserId(1L);a.setReviewStatus(1);a.setAppType(0);a.setScoringStrategy(0);return a;}
  public static ScoringResult rule(long id,int min,String attributes) {
    ScoringResult r=new ScoringResult();r.setId(id);r.setResultName("结果"+id);r.setResultDesc("解释");r.setResultScoreRange(min);r.setResultProp(attributes);return r;
  }
  public static class LocalLock extends ResourceLockService {
    @Override public <T>T withLock(String key,Work<T> work) {try{return work.run();}catch(RuntimeException e){throw e;}catch(Exception e){throw new RuntimeException(e);}}
  }
}
