package com.yupi.yudada.regression;
import com.yupi.yudada.service.*;
import com.yupi.yudada.service.impl.*;
import com.yupi.yudada.controller.QuestionController;
import com.yupi.yudada.model.dto.question.QuestionAddRequest;
import com.yupi.yudada.model.entity.*;
import com.yupi.yudada.model.vo.QuestionVO;
import com.yupi.yudada.exception.BusinessException;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class AccessRegressionTest {
 AppAccessService access;AppService apps;UserService users;
 @BeforeEach void init(){access=new AppAccessService();apps=mock(AppService.class);users=mock(UserService.class);ReflectionTestUtils.setField(access,"appService",apps);ReflectionTestUtils.setField(access,"userService",users);when(apps.getById(10L)).thenReturn(Fixtures.app());}
 @Test void strangerCannotWriteParentApp(){assertThrows(BusinessException.class,()->access.requireEdit(10L,Fixtures.user(2)));}
 @Test void ownerCanWrite(){assertEquals(10L,access.requireEdit(10L,Fixtures.user(1)).getId());}
 @Test void adminCanWrite(){User admin=Fixtures.user(2);when(users.isAdmin(admin)).thenReturn(true);assertEquals(10L,access.requireEdit(10L,admin).getId());}
 @Test void publicCannotReadDraftButOwnerCan(){App draft=Fixtures.app();draft.setReviewStatus(0);when(apps.getById(10L)).thenReturn(draft);assertThrows(BusinessException.class,()->access.requireRead(10L,(User)null));assertSame(draft,access.requireRead(10L,Fixtures.user(1)));}
 @Test void changingContentRequiresReviewAgain(){when(apps.updateById(any(App.class))).thenReturn(true);access.markChanged(10L,Fixtures.user(1));verify(apps).updateById(argThat(a->a.getReviewStatus()==0));}
 @Test void foreignQuestionCreateNeverSaves(){
   QuestionController controller=new QuestionController();QuestionService q=mock(QuestionService.class);MockHttpServletRequest request=new MockHttpServletRequest();
   ReflectionTestUtils.setField(controller,"userService",users);ReflectionTestUtils.setField(controller,"questionService",q);ReflectionTestUtils.setField(controller,"access",access);when(users.getLoginUser(request)).thenReturn(Fixtures.user(2));
   QuestionAddRequest body=new QuestionAddRequest();body.setAppId(10L);body.setQuestionContent(Fixtures.questions());
   assertThrows(BusinessException.class,()->controller.addQuestion(body,request));verifyNoInteractions(q);
 }
 @Test void ordinaryQuestionResponseHidesAnswersAndDoesNotChangeStoredJson(){
   QuestionServiceImpl service=new QuestionServiceImpl();ReflectionTestUtils.setField(service,"userService",users);ReflectionTestUtils.setField(service,"access",access);
   Question q=new Question();q.setId(3L);q.setAppId(10L);q.setUserId(1L);q.setQuestionContent(JSONUtil.toJsonStr(Fixtures.questions()));
   MockHttpServletRequest request=new MockHttpServletRequest();QuestionVO vo=service.getQuestionVO(q,request);
   assertNull(vo.getQuestionContent().get(0).getOptions().get(0).getScore());assertNull(vo.getQuestionContent().get(0).getOptions().get(0).getResult());assertTrue(q.getQuestionContent().contains("score"));
 }
 @Test void ownerQuestionResponseContainsScoringConfiguration(){
   QuestionServiceImpl service=new QuestionServiceImpl();ReflectionTestUtils.setField(service,"userService",users);ReflectionTestUtils.setField(service,"access",access);
   Question q=new Question();q.setAppId(10L);q.setQuestionContent(JSONUtil.toJsonStr(Fixtures.questions()));
   MockHttpServletRequest request=new MockHttpServletRequest();when(users.getLoginUserPermitNull(request)).thenReturn(Fixtures.user(1));
   assertEquals(1,service.getQuestionVO(q,request).getQuestionContent().get(0).getOptions().get(0).getScore());
 }
 @Test void bannedUserCannotReuseCachedSession(){
   UserServiceImpl service=spy(new UserServiceImpl());MockHttpServletRequest request=new MockHttpServletRequest();User cached=Fixtures.user(1);cached.setUserRole("admin");request.getSession().setAttribute(com.yupi.yudada.constant.UserConstant.USER_LOGIN_STATE,cached);
   User banned=Fixtures.user(1);banned.setUserRole("ban");doReturn(banned).when(service).getById(1L);
   assertFalse(service.isAdmin(request));assertThrows(BusinessException.class,()->service.getLoginUser(request));assertNull(request.getSession().getAttribute(com.yupi.yudada.constant.UserConstant.USER_LOGIN_STATE));
 }
 @Test void databaseDemotionOverridesCachedAdmin(){UserServiceImpl service=spy(new UserServiceImpl());MockHttpServletRequest request=new MockHttpServletRequest();User cached=Fixtures.user(1);cached.setUserRole("admin");request.getSession().setAttribute(com.yupi.yudada.constant.UserConstant.USER_LOGIN_STATE,cached);doReturn(Fixtures.user(1)).when(service).getById(1L);assertFalse(service.isAdmin(request));}
}
