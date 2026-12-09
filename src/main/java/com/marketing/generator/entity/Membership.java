package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("memberships")
@Schema(description = "会员等级配置")
public class Membership {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "会员等级: 1=免费 2=专业 3=企业")
    private Integer level;

    @Schema(description = "等级名称")
    private String name;

    @Schema(description = "等级描述")
    private String description;

    @Schema(description = "月度积分额度")
    private Integer monthlyCredits;

    @Schema(description = "功能权限列表(JSON数组字符串)")
    private String features;

    @Schema(description = "积分消耗折扣(0.8=8折)")
    private Double discount;

    @Schema(description = "月费(元)")
    private Double priceMonthly;

    @Schema(description = "年费(元)")
    private Double priceYearly;

    @Schema(description = "排序(升序)")
    private Integer sortOrder;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
