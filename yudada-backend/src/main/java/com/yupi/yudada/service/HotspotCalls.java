package com.yupi.yudada.service;

import cn.hutool.crypto.digest.DigestUtil;
import com.yupi.yudada.mapper.HotspotMapper;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class HotspotCalls {
    @Resource private HotspotMapper db;
    @Resource private HotspotContent codec;
    @Resource private HotspotService topics;
    @Resource private DeepSeekClient chat;
    @Resource private HotspotPaidClient web;
    @Resource private TransactionTemplate transactions;
    @Value("${hotspot.paid-enabled:true}") private boolean enabled=true;
    @Value("${hotspot.daily-calls:20}") private int maxCalls=20;
    @Value("${hotspot.daily-reserved-tokens:200000}") private long maxTokens=200000;
    public String day(){return LocalDate.now(ZoneId.of("Asia/Shanghai")).toString();}
    public Map<String,Object> budget() {
        Map<String,Object> result=new LinkedHashMap<>();result.put("enabled",enabled);result.put("day",day());result.put("maxCalls",maxCalls);result.put("maxTokens",maxTokens);
        Budget budget=db.budget(day());result.put("calls",budget==null?0:budget.getCalls());result.put("reservedTokens",budget==null?0:budget.getReservedTokens());return result;
    }
    public List<CallView> list(){return db.calls().stream().map(this::view).collect(Collectors.toList());}
    public CallView view(Call call) {
        CallView view=new CallView();view.setId(call.getId());view.setTopicId(call.getTopicId());view.setKind(call.getKind());view.setStatus(call.getStatus());view.setModel(call.getModel());
        view.setInputTokens(call.getInputTokens());view.setOutputTokens(call.getOutputTokens());view.setReservedTokens(call.getReservedTokens());view.setEstimatedFee(call.getEstimatedFee());
        view.setResult(codec.tree(call.getResultJson()));view.setErrorMessage(call.getErrorMessage());view.setCreateTime(call.getCreateTime());view.setUpdateTime(call.getUpdateTime());return view;
    }
    public CallView enqueue(CallRequest body,Long adminId) {
        codec.require(body!=null && body.isConfirmed(),"请确认本次付费调用后再执行");codec.require(enabled,"在线搜索与生成暂未启用");
        codec.require(body.getRequestId()!=null && body.getRequestId().matches("[a-f0-9]{32}"),"调用编号无效");
        codec.require(Arrays.asList("SEARCH","FETCH","GENERATE").contains(body.getKind()),"调用类型无效");
        CallPayload payload=new CallPayload();payload.setRevision(body.getRevision());
        if("SEARCH".equals(body.getKind())){web.requireConfigured();payload.setQuery(codec.shortText(body.getQuery(),128,"搜索词"));}
        if("FETCH".equals(body.getKind())){web.requireConfigured();payload.setUrl(codec.url(body.getUrl()));}
        String identity=codec.write(Arrays.asList(body.getKind(),body.getTopicId(),body.getRevision(),payload.getQuery(),payload.getUrl()));
        String hash=DigestUtil.sha256Hex(identity);
        return transactions.execute(tx->{
            // Serialize submissions from different administrators before checking the same request ID.
            db.budgetDay(day());
            db.lockBudget(day());
            Call prior=db.call(body.getRequestId());
            if(prior!=null){codec.require(Objects.equals(prior.getAdminId(),adminId) && prior.getRequestHash().equals(hash),"调用编号已经使用");return view(prior);}
            Call call=new Call();call.setId(body.getRequestId());call.setAdminId(adminId);call.setTopicId(body.getTopicId());call.setKind(body.getKind());call.setRequestHash(hash);
            if("GENERATE".equals(body.getKind())) {
                Topic topic=topics.requireTopic(body.getTopicId(),true);codec.require(topic.getRevision()==body.getRevision(),"草稿已更新，请先重新加载");
                Content content=codec.read(topic.getDraftJson(),Content.class);content.setQuestions(Collections.emptyList());codec.validate(content,false);codec.require(!content.getSources().isEmpty(),"请先添加并保存来源正文");
                payload.setContent(content);chat.requireConfigured();codec.require("deepseek-flash".equals(chat.modelName()),"热点生成当前仅支持 deepseek-flash，以保证额度估算一致");
                call.setModel(chat.modelName());call.setReservedTokens(chat.generationTokenBound(HotspotContent.SYSTEM,codec.prompt(content),codec.schema()));
            }else call.setModel("DeepSeek "+body.getKind());
            codec.require(maxCalls>0 && maxTokens>0 && db.reserve(day(),call.getReservedTokens(),maxCalls,maxTokens)==1,"今日调用次数或 Token 预留额度不足");
            call.setRequestJson(codec.write(payload));db.enqueue(call);return view(db.call(call.getId()));
        });
    }
    public void cancel(String id){codec.require(id!=null && id.matches("[a-f0-9]{32}"),"调用编号无效");codec.require(db.cancel(id)==1,"任务已开始或结束，无法取消");}
    public void execute(Call call) {
        try {
            // A kill switch also prevents previously queued work from making new calls.
            codec.require(enabled,"付费调用已停用");CallPayload payload=codec.read(call.getRequestJson(),CallPayload.class);Object result;
            if("SEARCH".equals(call.getKind())) {
                HotspotPaidClient.SearchResult response=web.search(payload.getQuery());result=response.getResults();call.setEstimatedFee(response.isBillable()?new BigDecimal("0.005"):BigDecimal.ZERO);
            }else if("FETCH".equals(call.getKind())) {result=web.fetch(payload.getUrl());call.setEstimatedFee(new BigDecimal("0.005"));}
            else {
                // One approved task means exactly one model request, including invalid JSON results.
                DeepSeekClient.Generated generated=chat.generateDetailed(HotspotContent.SYSTEM,codec.prompt(payload.getContent()),0,codec.schema());
                call.setInputTokens(generated.getInputTokens());call.setOutputTokens(generated.getOutputTokens());call.setModel(generated.getModel());
                if(call.getInputTokens()!=null && call.getOutputTokens()!=null)call.setEstimatedFee(BigDecimal.valueOf(call.getInputTokens()*2L+call.getOutputTokens()*8L,6));
                result=codec.generated(payload.getContent(),generated.getText());
            }
            call.setResultJson(codec.write(result));call.setStatus("SUCCESS");
            final Object output=result;
            transactions.execute(tx->{
                if("GENERATE".equals(call.getKind()) && db.save(call.getTopicId(),payload.getRevision(),codec.write(output))!=1)
                    call.setErrorMessage("草稿在生成期间发生变化，结果仅存于调用记录，请手动合并");
                codec.require(db.finish(call)==1,"任务状态已变化，请核对调用记录");return null;
            });
        }catch(Exception error) {
            // Upstream bodies and exception chains must never reach storage, logs or the browser.
            call.setStatus("FAILED");call.setErrorMessage("调用或题目校验失败，可能已产生费用；请检查来源及供应商用量，未自动重试");db.finish(call);
        }
    }
}
