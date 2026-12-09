package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.ContentMetricHourly;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface ContentMetricHourlyMapper extends BaseMapper<ContentMetricHourly> {

    /**
     * A11 幂等写入小时指标。
     */
    @Insert("INSERT INTO content_metric_hourly "
            + "(publish_record_id, flow_id, workspace_id, metric_date, metric_hour, "
            + "impressions, likes, comments, shares, clicks, conversions, spend, revenue) "
            + "VALUES (#{publishRecordId}, #{flowId}, #{workspaceId}, #{metricDate}, #{metricHour}, "
            + "#{impressions}, #{likes}, #{comments}, #{shares}, #{clicks}, #{conversions}, #{spend}, #{revenue}) "
            + "ON DUPLICATE KEY UPDATE "
            + "flow_id=VALUES(flow_id), workspace_id=VALUES(workspace_id), "
            + "impressions=VALUES(impressions), likes=VALUES(likes), comments=VALUES(comments), "
            + "shares=VALUES(shares), clicks=VALUES(clicks), conversions=VALUES(conversions), "
            + "spend=VALUES(spend), revenue=VALUES(revenue)")
    int upsertHourly(ContentMetricHourly metric);

    /**
     * A11 按发布小时聚合某用户日期范围内的效果。
     */
    @Select("SELECT h.metric_hour AS metricHour, "
            + "COALESCE(SUM(h.impressions), 0) AS impressions, "
            + "COALESCE(SUM(h.clicks), 0) AS clicks, "
            + "COALESCE(SUM(h.conversions), 0) AS conversions "
            + "FROM content_metric_hourly h "
            + "JOIN publish_flow f ON f.id = h.flow_id "
            + "WHERE f.user_id = #{userId} "
            + "AND h.metric_date >= #{startDate} AND h.metric_date <= #{endDate} "
            + "GROUP BY h.metric_hour ORDER BY h.metric_hour")
    List<Map<String, Object>> aggregateByHour(@Param("userId") Long userId,
                                              @Param("startDate") LocalDate startDate,
                                              @Param("endDate") LocalDate endDate);
}
