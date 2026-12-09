package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("market_templates")
@Schema(description = "应用市场模板")
public class MarketTemplate {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "模板名称")
    private String name;

    @Schema(description = "模板描述")
    private String description;

    @Schema(description = "分类: 营销/客服/数据/审核/语音/办公/代码/翻译/其他")
    private String category;

    @Schema(description = "图标(emoji或图标名称)")
    private String icon;

    @Schema(description = "预填参数JSON(含module与params)")
    private String templateConfig;

    @Schema(description = "变量schema声明(JSON)")
    private String variableSchema;

    @Schema(description = "作者")
    private String author;

    @Schema(description = "创作者用户ID")
    private Long creatorId;

    @Schema(description = "模板版本号")
    private Integer version;

    @Schema(description = "状态: draft/pending/published/rejected")
    private String status;

    @Schema(description = "是否推荐: 0否 1是")
    private Integer isRecommended;

    @Schema(description = "使用次数")
    private Integer useCount;

    @Schema(description = "评分(0-5)")
    private BigDecimal rating;

    @Schema(description = "评分人数")
    private Integer ratingCount;

    @Schema(description = "标签(逗号分隔)")
    private String tags;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
