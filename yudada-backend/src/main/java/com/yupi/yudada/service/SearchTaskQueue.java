package com.yupi.yudada.service;
import com.yupi.yudada.mapper.SearchTaskMapper;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
@Service
public class SearchTaskQueue {
    @Resource private SearchTaskMapper mapper;
    public void touch(Long appId){if(appId!=null && appId>0)mapper.touch(appId);}
}
