package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.dto.PublishMetricCandidate;
import com.marketing.generator.entity.PublishRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PublishRecordMapper extends BaseMapper<PublishRecord> {

    /**
     * A2 指标同步候选：已发布成功、绑定了账号、属于试点平台的最近记录。
     */
    @Select("<script>"
            + "SELECT r.id AS recordId, r.flow_id AS flowId, r.platform AS platform, "
            + "r.account_id AS accountId, f.user_id AS userId, f.workspace_id AS workspaceId "
            + "FROM publish_record r JOIN publish_flow f ON f.id = r.flow_id "
            + "WHERE r.account_id IS NOT NULL AND r.status = 'success' "
            + "AND r.created_at &gt;= #{since} "
            + "<if test='userId != null'> AND f.user_id = #{userId} </if>"
            + "AND r.platform IN "
            + "<foreach collection='platforms' item='p' open='(' separator=',' close=')'>#{p}</foreach> "
            + "ORDER BY r.id DESC LIMIT #{limit}"
            + "</script>")
    List<PublishMetricCandidate> selectSyncCandidates(@Param("platforms") List<String> platforms,
                                                      @Param("since") LocalDateTime since,
                                                      @Param("limit") int limit,
                                                      @Param("userId") Long userId);

    /**
     * B12: 按 post_id / post_url 批量查询发布记录，消除 CSV 导入逐行 N+1。
     * 调用方需保证两个列表不同时为空。
     */
    @Select("<script>"
            + "SELECT * FROM publish_record WHERE "
            + "<trim prefixOverrides=\"OR \">"
            + "<foreach collection='postIds' item='pid'> OR post_id = #{pid} </foreach>"
            + "<foreach collection='postUrls' item='purl'> OR post_url = #{purl} </foreach>"
            + "</trim>"
            + "</script>")
    List<PublishRecord> selectByPostIdsOrUrls(@Param("postIds") List<String> postIds,
                                              @Param("postUrls") List<String> postUrls);
}
