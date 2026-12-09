package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.entity.MarketTemplate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface MarketTemplateMapper extends BaseMapper<MarketTemplate> {

    /**
     * 模板效果榜：按模板聚合内容效果数据。
     */
    @Select("SELECT t.id AS templateId, t.name AS templateName, t.category AS category, "
            + "t.use_count AS useCount, "
            + "COUNT(DISTINCT f.id) AS contentCount, "
            + "COALESCE(SUM(m.impressions), 0) AS impressions, "
            + "COALESCE(SUM(m.likes), 0) AS likes, "
            + "COALESCE(SUM(m.comments), 0) AS comments, "
            + "COALESCE(SUM(m.shares), 0) AS shares, "
            + "COALESCE(SUM(m.conversions), 0) AS conversions, "
            + "COALESCE(SUM(m.revenue), 0) AS revenue "
            + "FROM market_templates t "
            + "JOIN publish_flow f ON f.template_id = t.id "
            + "JOIN content_metric_daily m ON m.flow_id = f.id "
            + "WHERE t.status = 'published' "
            + "GROUP BY t.id, t.name, t.category, t.use_count "
            + "ORDER BY conversions DESC, impressions DESC, t.use_count DESC "
            + "LIMIT #{limit}")
    List<TemplateEffectVO> selectEffectRanking(@Param("limit") int limit);

    @Select("SELECT t.id AS templateId, t.name AS templateName, t.category AS category, "
            + "t.use_count AS useCount, "
            + "COUNT(DISTINCT f.id) AS contentCount, "
            + "COALESCE(SUM(m.impressions), 0) AS impressions, "
            + "COALESCE(SUM(m.likes), 0) AS likes, "
            + "COALESCE(SUM(m.comments), 0) AS comments, "
            + "COALESCE(SUM(m.shares), 0) AS shares, "
            + "COALESCE(SUM(m.conversions), 0) AS conversions, "
            + "COALESCE(SUM(m.revenue), 0) AS revenue "
            + "FROM market_templates t "
            + "LEFT JOIN publish_flow f ON f.template_id = t.id "
            + "LEFT JOIN content_metric_daily m ON m.flow_id = f.id "
            + "WHERE t.id = #{templateId} "
            + "GROUP BY t.id, t.name, t.category, t.use_count")
    TemplateEffectVO selectEffectOf(@Param("templateId") Long templateId);
}
