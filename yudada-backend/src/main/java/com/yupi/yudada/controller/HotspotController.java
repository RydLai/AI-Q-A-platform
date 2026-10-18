package com.yupi.yudada.controller;

import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.common.*;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import com.yupi.yudada.service.*;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.*;

@RestController @RequestMapping(value="/hotspot",produces="application/json")
public class HotspotController {
    @Resource private HotspotService topics;
    @Resource private HotspotCalls calls;
    @Resource private HotspotSearch search;
    @Resource private UserService users;
    @Resource private HotspotContent codec;
    @GetMapping("/admin/demo") @AuthCheck(mustRole="admin") public BaseResponse<Content> demo() throws java.io.IOException {
        try(java.io.InputStream stream=getClass().getResourceAsStream("/hotspot-demo.json");java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream()) {
            if(stream==null)throw new IllegalStateException("Missing hotspot demonstration data");
            byte[] block=new byte[4096];int size;while((size=stream.read(block))!=-1)bytes.write(block,0,size);
            return ResultUtils.success(codec.read(new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8),Content.class));
        }
    }
    @GetMapping("/topics") public BaseResponse<List<Card>> list(@RequestParam(defaultValue="1") int page,@RequestParam(required=false) String keyword) {
        return ResultUtils.success(keyword==null || keyword.trim().isEmpty()?topics.list(page):search.search(keyword,page));
    }
    @GetMapping("/topic") public BaseResponse<Card> detail(@RequestParam String id){return ResultUtils.success(topics.card(topics.visible(id)));}
    @PostMapping("/start") public BaseResponse<AttemptView> start(@RequestBody Start body,HttpServletRequest req){return ResultUtils.success(topics.start(body,users.getLoginUser(req).getId()));}
    @GetMapping("/attempt") public BaseResponse<AttemptView> attempt(@RequestParam String id,HttpServletRequest req){return ResultUtils.success(topics.get(id,users.getLoginUser(req).getId()));}
    @PostMapping("/choices") public BaseResponse<Boolean> choices(@RequestBody AnswerRequest body,HttpServletRequest req){topics.saveChoices(body,users.getLoginUser(req).getId());return ResultUtils.success(true);}
    @PostMapping("/submit") public BaseResponse<AttemptView> submit(@RequestBody AnswerRequest body,HttpServletRequest req){return ResultUtils.success(topics.submit(body,users.getLoginUser(req).getId()));}
    @GetMapping("/admin/topics") @AuthCheck(mustRole="admin") public BaseResponse<List<Editor>> adminTopics(){return ResultUtils.success(topics.adminList());}
    @PostMapping("/admin/save") @AuthCheck(mustRole="admin") public BaseResponse<Editor> save(@RequestBody Save body){return ResultUtils.success(topics.save(body));}
    @PostMapping("/admin/publish") @AuthCheck(mustRole="admin") public BaseResponse<Editor> publish(@RequestBody Change body){return ResultUtils.success(topics.publish(body));}
    @PostMapping("/admin/offline") @AuthCheck(mustRole="admin") public BaseResponse<Boolean> offline(@RequestBody Change body){topics.offline(body);return ResultUtils.success(true);}
    @GetMapping("/admin/budget") @AuthCheck(mustRole="admin") public BaseResponse<Map<String,Object>> budget(){return ResultUtils.success(calls.budget());}
    @GetMapping("/admin/calls") @AuthCheck(mustRole="admin") public BaseResponse<List<CallView>> calls(){return ResultUtils.success(calls.list());}
    @PostMapping("/admin/queue") @AuthCheck(mustRole="admin") public BaseResponse<CallView> queue(@RequestBody CallRequest body,HttpServletRequest req){return ResultUtils.success(calls.enqueue(body,users.getLoginUser(req).getId()));}
    @PostMapping("/admin/cancel") @AuthCheck(mustRole="admin") public BaseResponse<Boolean> cancel(@RequestBody Change body){calls.cancel(body==null?null:body.getId());return ResultUtils.success(true);}
    @PostMapping("/admin/reindex") @AuthCheck(mustRole="admin") public BaseResponse<Boolean> rebuild(){search.rebuild();return ResultUtils.success(true);}
}
