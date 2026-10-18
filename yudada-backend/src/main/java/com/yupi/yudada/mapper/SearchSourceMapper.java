package com.yupi.yudada.mapper;
import com.yupi.yudada.model.entity.*;
import org.apache.ibatis.annotations.*;
import java.util.List;
public interface SearchSourceMapper {
    @Select("SELECT * FROM app WHERE isDelete=0 AND id>#{after} ORDER BY id LIMIT #{limit}")
    List<App> scan(@Param("after")long after,@Param("limit")int limit);
    @Select({"<script>SELECT q.* FROM question q WHERE q.isDelete=0 AND q.appId IN",
            "<foreach item='id' collection='ids' open='(' separator=',' close=')'>#{id}</foreach>",
            "AND q.id=(SELECT latest.id FROM question latest WHERE latest.appId=q.appId AND latest.isDelete=0 ORDER BY latest.createTime DESC,latest.id DESC LIMIT 1)</script>"})
    List<Question> latestQuestions(@Param("ids")List<Long> ids);
}
