package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.dto.ContentMetricRow;
import com.marketing.generator.entity.ContentMetricDaily;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface ContentMetricDailyMapper extends BaseMapper<ContentMetricDaily> {

    /**
     * A2 幂等写入：唯一键 (publish_record_id, metric_date) 冲突时更新指标与溯源字段。
     */
    @Insert("INSERT INTO content_metric_daily "
            + "(publish_record_id, flow_id, workspace_id, platform, metric_date, "
            + "impressions, likes, comments, shares, clicks, conversions, spend, revenue, "
            + "raw_json, source, sync_batch, synced_at) "
            + "VALUES (#{publishRecordId}, #{flowId}, #{workspaceId}, #{platform}, #{metricDate}, "
            + "#{impressions}, #{likes}, #{comments}, #{shares}, #{clicks}, #{conversions}, #{spend}, #{revenue}, "
            + "#{rawJson}, #{source}, #{syncBatch}, #{syncedAt}) "
            + "ON DUPLICATE KEY UPDATE "
            + "flow_id=VALUES(flow_id), workspace_id=VALUES(workspace_id), platform=VALUES(platform), "
            + "impressions=VALUES(impressions), likes=VALUES(likes), comments=VALUES(comments), "
            + "shares=VALUES(shares), clicks=VALUES(clicks), conversions=VALUES(conversions), "
            + "spend=VALUES(spend), revenue=VALUES(revenue), raw_json=VALUES(raw_json), "
            + "source=VALUES(source), sync_batch=VALUES(sync_batch), synced_at=VALUES(synced_at)")
    int upsertDaily(ContentMetricDaily metric);

    /**
     * 按用户与日期范围查询指标，并带出发布流上的模板/品牌，用于聚合看板。
     */
    @Select("SELECT m.id, m.publish_record_id, m.flow_id, m.platform, m.metric_date, "
            + "m.impressions, m.likes, m.comments, m.shares, m.clicks, m.conversions, "
            + "m.spend, m.revenue, f.template_id, f.brand_id, "
            + "f.title AS flow_title, f.scheduled_at, r.post_url "
            + "FROM content_metric_daily m "
            + "JOIN publish_flow f ON f.id = m.flow_id "
            + "LEFT JOIN publish_record r ON r.id = m.publish_record_id "
            + "WHERE f.user_id = #{userId} "
            + "AND m.metric_date >= #{startDate} AND m.metric_date <= #{endDate} "
            + "ORDER BY m.metric_date ASC, m.id ASC")
    List<ContentMetricRow> selectDashboardRows(@Param("userId") Long userId,
                                               @Param("startDate") LocalDate startDate,
                                               @Param("endDate") LocalDate endDate);

    /**
     * B14 批量删除早于 cutoff 的日指标，按 id 排序避免长事务。
     */
    @Delete("DELETE FROM content_metric_daily WHERE metric_date < #{cutoff} ORDER BY id LIMIT #{limit}")
    int deleteOlderThan(@Param("cutoff") LocalDate cutoff, @Param("limit") int limit);
}
