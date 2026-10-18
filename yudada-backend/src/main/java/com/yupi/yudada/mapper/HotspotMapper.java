package com.yupi.yudada.mapper;

import com.yupi.yudada.model.dto.hotspot.HotspotModels.*;
import org.apache.ibatis.annotations.*;
import java.util.*;

@Mapper
public interface HotspotMapper {
    @Select("SELECT * FROM hot_topic WHERE id=#{id}") Topic topic(String id);
    @Select("SELECT * FROM hot_topic WHERE id=#{id} FOR UPDATE") Topic lockTopic(String id);
    @Select("SELECT * FROM hot_topic ORDER BY updateTime DESC,id DESC LIMIT 100") List<Topic> adminTopics();
    @Select("SELECT * FROM hot_topic WHERE status='PUBLISHED' ORDER BY eventDate DESC,id DESC LIMIT #{offset},12") List<Topic> topics(@Param("offset") int offset);
    @Insert("INSERT INTO hot_topic(id,draftJson) VALUES(#{id},#{draftJson})") int create(Topic row);
    @Update("UPDATE hot_topic SET draftJson=#{json},revision=revision+1,updateTime=NOW(3) WHERE id=#{id} AND revision=#{revision}")
    int save(@Param("id") String id,@Param("revision") int revision,@Param("json") String json);
    @Insert("INSERT INTO hot_version(topicId,version,contentJson) VALUES(#{topicId},#{version},#{contentJson})") int version(Version version);
    @Select("SELECT * FROM hot_version WHERE topicId=#{id} AND version=#{version}") Version versionAt(@Param("id") String id,@Param("version") int version);
    @Update("UPDATE hot_topic SET title=#{title},summary=#{summary},category=#{category},eventDate=#{eventDate},status='PUBLISHED',publishedVersion=#{publishedVersion},revision=revision+1,searchRevision=searchRevision+1,searchDirty=1,updateTime=NOW(3) WHERE id=#{id} AND revision=#{revision}")
    int publish(Topic row);
    @Update("UPDATE hot_topic SET status='OFFLINE',revision=revision+1,searchRevision=searchRevision+1,searchDirty=1,updateTime=NOW(3) WHERE id=#{id} AND revision=#{revision}") int offline(@Param("id") String id,@Param("revision") int revision);
    @Select("SELECT * FROM hot_topic WHERE searchDirty=1 ORDER BY updateTime LIMIT 20") List<Topic> dirty();
    @Update("UPDATE hot_topic SET searchDirty=0 WHERE id=#{id} AND searchRevision=#{revision}") int indexed(@Param("id") String id,@Param("revision") int revision);
    @Update("UPDATE hot_topic SET searchDirty=1") int rebuild();
    @Insert("INSERT IGNORE INTO hot_attempt(id,userId,topicId,version,draftJson,resultsJson) VALUES(#{id},#{userId},#{topicId},#{version},'[]','[]')") int start(Attempt attempt);
    @Select("SELECT * FROM hot_attempt WHERE userId=#{userId} AND topicId=#{topicId} AND version=#{version}") Attempt active(@Param("userId") Long userId,@Param("topicId") String topicId,@Param("version") int version);
    @Select("SELECT * FROM hot_attempt WHERE id=#{id}") Attempt attempt(String id);
    @Select("SELECT * FROM hot_attempt WHERE id=#{id} FOR UPDATE") Attempt lockAttempt(String id);
    @Update("UPDATE hot_attempt SET stage=#{stage},status=#{status},draftJson=#{draftJson},resultsJson=#{resultsJson},updateTime=NOW(3) WHERE id=#{id}") int attemptSave(Attempt attempt);
    @Insert("INSERT IGNORE INTO hot_completion(userId,topicId,stars,correctCount,version) VALUES(#{userId},#{topicId},#{stars},#{correct},#{version})")
    int complete(@Param("userId") Long userId,@Param("topicId") String topicId,@Param("stars") int stars,@Param("correct") int correct,@Param("version") int version);
    @Select("SELECT COUNT(*) FROM hot_completion WHERE userId=#{userId} AND topicId=#{topicId}") int rewarded(@Param("userId") Long userId,@Param("topicId") String topicId);
    @Insert("INSERT IGNORE INTO hot_budget(`day`) VALUES(#{day})") int budgetDay(String day);
    @Update("UPDATE hot_budget SET calls=calls+1,reservedTokens=reservedTokens+#{tokens} WHERE `day`=#{day} AND calls<#{maxCalls} AND reservedTokens+#{tokens}<=#{maxTokens}")
    int reserve(@Param("day") String day,@Param("tokens") int tokens,@Param("maxCalls") int maxCalls,@Param("maxTokens") long maxTokens);
    @Select("SELECT * FROM hot_budget WHERE `day`=#{day}") Budget budget(String day);
    @Select("SELECT * FROM hot_budget WHERE `day`=#{day} FOR UPDATE") Budget lockBudget(String day);
    @Insert("INSERT INTO hot_call(id,adminId,topicId,kind,status,requestHash,requestJson,model,reservedTokens) VALUES(#{id},#{adminId},#{topicId},#{kind},'QUEUED',#{requestHash},#{requestJson},#{model},#{reservedTokens})") int enqueue(Call call);
    @Select("SELECT * FROM hot_call WHERE id=#{id}") Call call(String id);
    @Select("SELECT * FROM hot_call ORDER BY createTime DESC,id DESC LIMIT 50") List<Call> calls();
    @Select("SELECT * FROM hot_call WHERE status='QUEUED' ORDER BY createTime,id LIMIT 1") Call next();
    @Update("UPDATE hot_call SET status='RUNNING',updateTime=NOW(3) WHERE id=#{id} AND status='QUEUED'") int claim(String id);
    @Update("UPDATE hot_call SET status=#{status},resultJson=#{resultJson},model=#{model},inputTokens=#{inputTokens},outputTokens=#{outputTokens},estimatedFee=#{estimatedFee},errorMessage=#{errorMessage},updateTime=NOW(3) WHERE id=#{id} AND status='RUNNING'") int finish(Call call);
    @Update("UPDATE hot_call SET status='CANCELLED',errorMessage='管理员取消，未调用接口',updateTime=NOW(3) WHERE id=#{id} AND status='QUEUED'") int cancel(String id);
    @Update("UPDATE hot_call SET status='UNKNOWN',errorMessage='任务中断或超时，请核对供应商用量；不会自动重试',updateTime=NOW(3) WHERE status='RUNNING' AND updateTime<DATE_SUB(NOW(3),INTERVAL 5 MINUTE)") int recover();
}
