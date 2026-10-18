package com.yupi.yudada.mapper;
import com.yupi.yudada.model.dto.search.SearchModels.Task;
import org.apache.ibatis.annotations.*;
import java.util.List;
public interface SearchTaskMapper {
    @Insert("INSERT INTO search_index_task(appId,version,updateTime,retryAt,failures) VALUES(#{id},1,CURRENT_TIMESTAMP(3),CURRENT_TIMESTAMP(3),0) ON DUPLICATE KEY UPDATE version=version+1,updateTime=CURRENT_TIMESTAMP(3),retryAt=CURRENT_TIMESTAMP(3),failures=0")
    void touch(@Param("id")Long id);
    @Select("SELECT appId,version FROM search_index_task WHERE retryAt<=CURRENT_TIMESTAMP(3) ORDER BY retryAt,appId LIMIT #{limit}")
    List<Task> pending(@Param("limit")int limit);
    @Delete("DELETE FROM search_index_task WHERE appId=#{id} AND version=#{version}")
    int acknowledge(@Param("id")Long id,@Param("version")Long version);
    @Update("UPDATE search_index_task SET failures=failures+1,retryAt=DATE_ADD(CURRENT_TIMESTAMP(3),INTERVAL 30 SECOND) WHERE appId=#{id} AND version=#{version}")
    void failed(@Param("id")Long id,@Param("version")Long version);
    @Select("SELECT COUNT(*) FROM search_index_task") long count();
}
