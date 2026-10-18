package com.yupi.yudada.controller;
import com.yupi.yudada.annotation.AuthCheck;
import com.yupi.yudada.common.*;
import com.yupi.yudada.model.dto.search.SearchModels.*;
import com.yupi.yudada.service.*;
import com.yupi.yudada.job.SiteSearchSyncJob;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.Map;
@RestController
@RequestMapping(value="/search",produces="application/json")
public class SiteSearchController {
    @Resource private SiteSearchService search;
    @Resource private SiteSearchIndex index;
    @Resource private SiteSearchSyncJob job;
    @PostMapping("/apps")
    public BaseResponse<Result> apps(@RequestBody Request body,HttpServletRequest request){return ResultUtils.success(search.search(body,request));}
    @PostMapping("/close")
    public BaseResponse<Boolean> close(@RequestBody CloseRequest body){if(body!=null)search.close(body.getCursor());return ResultUtils.success(true);}
    @PostMapping("/rebuild") @AuthCheck(mustRole="admin")
    public BaseResponse<Long> rebuild(){return ResultUtils.success(index.rebuild());}
    @GetMapping("/status") @AuthCheck(mustRole="admin")
    public BaseResponse<Map<String,Object>> status(){return ResultUtils.success(job.status());}
}
