package com.yupi.yudada.service;

import com.yupi.yudada.common.ErrorCode;
import com.yupi.yudada.exception.BusinessException;
import com.yupi.yudada.mapper.HotspotMapper;
import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class HotspotService {
    @Resource private HotspotMapper db;
    @Resource private HotspotContent codec;
    @Resource private TransactionTemplate transactions;
    public static String id(){return UUID.randomUUID().toString().replace("-","");}
    public Topic requireTopic(String id,boolean lock) {
        codec.require(id!=null && id.matches("[a-f0-9]{32}"),"专题编号无效");Topic topic=lock?db.lockTopic(id):db.topic(id);
        if(topic==null)throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"专题不存在");return topic;
    }
    public Topic visible(String id) {
        Topic topic=requireTopic(id,false);if(!"PUBLISHED".equals(topic.getStatus()))throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"专题暂未发布或已下架");return topic;
    }
    public Card card(Topic topic) {
        Card card=new Card();card.setId(topic.getId());card.setTitle(topic.getTitle());card.setSummary(topic.getSummary());
        card.setCategory(topic.getCategory());card.setEventDate(topic.getEventDate());card.setVersion(topic.getPublishedVersion());return card;
    }
    public List<Card> list(int page){codec.require(page>=1 && page<=1000,"页码无效");return db.topics((page-1)*12).stream().map(this::card).collect(Collectors.toList());}
    private Editor editor(Topic topic) {
        Editor view=new Editor();view.setId(topic.getId());view.setRevision(topic.getRevision());view.setStatus(topic.getStatus());view.setPublishedVersion(topic.getPublishedVersion());view.setContent(codec.read(topic.getDraftJson(),Content.class));return view;
    }
    public List<Editor> adminList(){return db.adminTopics().stream().map(this::editor).collect(Collectors.toList());}
    public Editor save(Save body) {
        codec.require(body!=null,"内容不能为空");codec.validate(body.getContent(),false);
        return transactions.execute(tx->{
            if(body.getId()==null || body.getId().isEmpty()) {
                Topic row=new Topic();row.setId(id());row.setDraftJson(codec.write(body.getContent()));db.create(row);return editor(requireTopic(row.getId(),false));
            }
            Topic row=requireTopic(body.getId(),true);codec.require(row.getRevision()==body.getRevision(),"草稿已更新，请重新加载后编辑");
            codec.require(db.save(row.getId(),row.getRevision(),codec.write(body.getContent()))==1,"保存冲突，请重新加载");return editor(requireTopic(row.getId(),false));
        });
    }
    public Editor publish(Change body) {
        codec.require(body!=null && body.isReviewed(),"请先确认人工审核资料、题目及其证据");return transactions.execute(tx->{
            Topic row=requireTopic(body.getId(),true);codec.require(row.getRevision()==body.getRevision(),"草稿已更新，请重新加载");
            Content content=codec.read(row.getDraftJson(),Content.class);codec.validate(content,true);
            Version version=new Version();version.setTopicId(row.getId());version.setVersion(row.getPublishedVersion()+1);version.setContentJson(codec.write(content));db.version(version);
            row.setTitle(content.getTitle());row.setSummary(content.getSummary());row.setCategory(content.getCategory());row.setEventDate(content.getEventDate());row.setPublishedVersion(version.getVersion());
            codec.require(db.publish(row)==1,"发布冲突，请重试");return editor(requireTopic(row.getId(),false));
        });
    }
    public void offline(Change body) {
        codec.require(body!=null,"请选择专题");transactions.execute(tx->{Topic row=requireTopic(body.getId(),true);
            codec.require(db.offline(row.getId(),body.getRevision())==1,"专题已更新，请重新加载");return null;});
    }
    private Content version(Attempt attempt) {
        Version version=db.versionAt(attempt.getTopicId(),attempt.getVersion());
        if(version==null)throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"专题版本不存在");return codec.read(version.getContentJson(),Content.class);
    }
    private Attempt owned(String id,Long userId,boolean lock) {
        codec.require(id!=null && id.matches("[a-f0-9]{32}"),"挑战编号无效");Attempt row=lock?db.lockAttempt(id):db.attempt(id);
        if(row==null || !Objects.equals(row.getUserId(),userId))throw new BusinessException(ErrorCode.NOT_FOUND_ERROR,"挑战记录不存在");
        visible(row.getTopicId());return row;
    }
    public AttemptView start(Start body,Long userId) {
        codec.require(body!=null,"请选择专题");return transactions.execute(tx->{
            Topic topic=requireTopic(body.getTopicId(),true);codec.require("PUBLISHED".equals(topic.getStatus()),"专题尚未发布或已下架");
            Attempt row=new Attempt();row.setId(id());row.setUserId(userId);row.setTopicId(topic.getId());row.setVersion(topic.getPublishedVersion());db.start(row);
            row=db.active(userId,topic.getId(),topic.getPublishedVersion());row=owned(row.getId(),userId,true);
            if(body.isReplay() && "COMPLETED".equals(row.getStatus())) {
                row.setStage(1);row.setStatus("ACTIVE");row.setDraftJson("[]");row.setResultsJson("[]");db.attemptSave(row);
            }
            return view(row);
        });
    }
    public AttemptView get(String id,Long userId){return view(owned(id,userId,false));}
    public void saveChoices(AnswerRequest body,Long userId) {
        codec.require(body!=null,"请选择答案");transactions.execute(tx->{
            Attempt row=owned(body.getAttemptId(),userId,true);activeStage(row,body.getStage());choices(body.getChoices(),false);
            row.setDraftJson(codec.write(body.getChoices()));db.attemptSave(row);return null;
        });
    }
    private void choices(List<String> values,boolean full) {
        codec.require(values!=null && values.size()==3,"每关须提交三个选项");
        codec.require(values.stream().allMatch(v->(!full && (v==null || v.isEmpty())) || (v!=null && v.matches("[A-D]"))),"选项须为 A 至 D");
    }
    private void activeStage(Attempt row,int stage){codec.require("ACTIVE".equals(row.getStatus()) && stage==row.getStage(),"关卡状态已变化，请重新加载");}
    public AttemptView submit(AnswerRequest body,Long userId) {
        codec.require(body!=null && body.getRequestId()!=null && body.getRequestId().matches("[a-f0-9]{32}"),"提交编号无效");choices(body.getChoices(),true);
        return transactions.execute(tx->{
            Attempt row=owned(body.getAttemptId(),userId,true);List<StageResult> results=codec.list(row.getResultsJson(),StageResult.class);
            for(StageResult result:results)if(result.getRequestId().equals(body.getRequestId())) {
                codec.require(result.getStage()==body.getStage() && result.getChoices().equals(body.getChoices()),"提交编号不可用于不同答案");return view(row);
            }
            activeStage(row,body.getStage());codec.require(results.size()<90,"本轮练习次数已达上限，请联系管理员");
            Content content=version(row);StageResult result=new StageResult();result.setStage(row.getStage());result.setRequestId(body.getRequestId());result.setChoices(new ArrayList<>(body.getChoices()));result.setReviews(new ArrayList<>());
            for(int i=0;i<3;i++) {
                Question q=content.getQuestions().get((row.getStage()-1)*3+i);String correct=q.getOptions().stream().filter(o->Integer.valueOf(1).equals(o.getScore())).findFirst().get().getKey();
                Review review=new Review();review.setTitle(q.getTitle());review.setSelected(body.getChoices().get(i));review.setCorrectAnswer(correct);review.setCorrect(correct.equals(review.getSelected()));review.setExplanation(q.getExplanation());review.setEvidence(q.getEvidence());
                for(Source source:content.getSources())if(q.getCitations().contains(source.getNumber())) {
                    Source citation=new Source();citation.setNumber(source.getNumber());citation.setTitle(source.getTitle());citation.setUrl(source.getUrl());citation.setPublishedAt(source.getPublishedAt());
                    // Never send the complete article, which may reveal answers to later stages.
                    citation.setText(q.getEvidence());review.getSources().add(citation);
                }
                if(review.isCorrect())result.setCorrectCount(result.getCorrectCount()+1);result.getReviews().add(review);
            }
            result.setPassed(result.getCorrectCount()>=2);results.add(result);row.setResultsJson(codec.write(results));row.setDraftJson("[]");
            if(result.isPassed())row.setStage(row.getStage()+1);
            if(row.getStage()==4) {
                row.setStatus("COMPLETED");int correct=results.stream().filter(StageResult::isPassed).mapToInt(StageResult::getCorrectCount).sum();
                db.complete(userId,row.getTopicId(),stars(correct),correct,row.getVersion());
            }
            db.attemptSave(row);return view(row);
        });
    }
    private int stars(int correct){return correct==9?3:correct>=7?2:1;}
    public AttemptView view(Attempt row) {
        Content content=version(row);AttemptView view=new AttemptView();view.setId(row.getId());view.setTopicId(row.getTopicId());view.setTitle(content.getTitle());view.setVersion(row.getVersion());view.setStage(row.getStage());view.setStatus(row.getStatus());
        view.setDraftChoices(codec.list(row.getDraftJson(),String.class));List<StageResult> results=codec.list(row.getResultsJson(),StageResult.class);view.setResults(results);
        int correct=results.stream().filter(StageResult::isPassed).mapToInt(StageResult::getCorrectCount).sum();view.setCorrectCount(correct);view.setStars("COMPLETED".equals(row.getStatus())?stars(correct):0);
        view.setRewarded(db.rewarded(row.getUserId(),row.getTopicId())>0);view.setQuestions(new ArrayList<>());
        if(row.getStage()<=3)for(Question q:content.getQuestions().subList((row.getStage()-1)*3,row.getStage()*3)) {
            QuestionView question=new QuestionView();question.setTitle(q.getTitle());question.setOptions(q.getOptions().stream().map(o->{OptionView option=new OptionView();option.setKey(o.getKey());option.setValue(o.getValue());return option;}).collect(Collectors.toList()));view.getQuestions().add(question);
        }
        return view;
    }
}
