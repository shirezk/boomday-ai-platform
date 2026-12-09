package com.marketing.generator.dto;

import com.marketing.generator.entity.MarketTemplate;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "应用市场模板视图")
public class MarketTemplateVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "模板名称", example = "小红书爆款种草文案")
    private String name;

    @Schema(description = "模板描述")
    private String description;

    @Schema(description = "分类", example = "营销")
    private String category;

    @Schema(description = "图标", example = "📕")
    private String icon;

    @Schema(description = "预填参数JSON(含module与params)")
    private String templateConfig;

    @Schema(description = "变量schema声明(JSON)")
    private String variableSchema;

    @Schema(description = "作者", example = "运营官")
    private String author;

    @Schema(description = "创作者用户ID")
    private Long creatorId;

    @Schema(description = "模板版本号")
    private Integer version;

    @Schema(description = "状态: draft/pending/published/rejected", example = "published")
    private String status;

    @Schema(description = "是否推荐: 0否 1是", example = "1")
    private Integer isRecommended;

    @Schema(description = "使用次数", example = "1280")
    private Integer useCount;

    @Schema(description = "评分(0-5)", example = "4.80")
    private BigDecimal rating;

    @Schema(description = "评分人数", example = "96")
    private Integer ratingCount;

    @Schema(description = "标签(逗号分隔)", example = "小红书,种草,文案")
    private String tags;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;

    public static MarketTemplateVO from(MarketTemplate entity) {
        if (entity == null) {
            return null;
        }
        MarketTemplateVO vo = new MarketTemplateVO();
        vo.setId(entity.getId());
        vo.setName(entity.getName());
        vo.setDescription(entity.getDescription());
        vo.setCategory(entity.getCategory());
        vo.setIcon(entity.getIcon());
        vo.setTemplateConfig(entity.getTemplateConfig());
        vo.setVariableSchema(entity.getVariableSchema());
        vo.setAuthor(entity.getAuthor());
        vo.setCreatorId(entity.getCreatorId());
        vo.setVersion(entity.getVersion());
        vo.setStatus(entity.getStatus());
        vo.setIsRecommended(entity.getIsRecommended());
        vo.setUseCount(entity.getUseCount());
        vo.setRating(entity.getRating());
        vo.setRatingCount(entity.getRatingCount());
        vo.setTags(entity.getTags());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
