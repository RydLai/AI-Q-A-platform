package com.yupi.yudada.controller;

import com.yupi.yudada.common.BaseResponse;
import com.yupi.yudada.common.ResultUtils;
import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.ThrowUtils;
import com.yupi.yudada.model.dto.knowledge.KnowledgeModels.*;
import com.yupi.yudada.service.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.List;

@RestController
@RequestMapping(value="/knowledge",produces=org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
public class KnowledgeBaseController {
    @Resource private UserService users;
    @Resource private KnowledgeService knowledge;
    @PostMapping("/add")
    public BaseResponse<DocumentView> add(@RequestParam("file") MultipartFile file,HttpServletRequest request) {
        return ResultUtils.success(knowledge.upload(file,users.getLoginUser(request)));
    }
    @GetMapping("/documents")
    public BaseResponse<List<DocumentView>> documents(HttpServletRequest request) {
        return ResultUtils.success(knowledge.list(users.getLoginUser(request)));
    }
    @PostMapping("/delete")
    public BaseResponse<Boolean> delete(@RequestBody DeleteRequest body,HttpServletRequest request) {
        com.yupi.yudada.model.entity.User user=users.getLoginUser(request);
        ThrowUtils.throwIf(body==null,ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(knowledge.delete(body.getDocumentId(),user));
    }
    @PostMapping("/ask")
    public BaseResponse<Answer> ask(@RequestBody AskRequest body,HttpServletRequest request) {
        return ResultUtils.success(knowledge.ask(body,users.getLoginUser(request)));
    }
    @GetMapping("/status")
    public BaseResponse<Status> status(HttpServletRequest request) {
        return ResultUtils.success(knowledge.status(users.getLoginUser(request)));
    }
    @PostMapping("/questions")
    public BaseResponse<QuestionsResult> questions(@RequestBody QuestionsRequest body,HttpServletRequest request) {
        return ResultUtils.success(knowledge.questions(body,users.getLoginUser(request)));
    }
    /* Configuration status and provider check are intentionally separate. */
    @PostMapping("/check")
    public BaseResponse<Status> check(HttpServletRequest request) {
        return ResultUtils.success(knowledge.check(users.getLoginUser(request)));
    }
}
