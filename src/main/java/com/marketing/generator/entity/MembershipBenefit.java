package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("membership_benefit")
@Schema(description = "会员权益配置")
public class MembershipBenefit {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "会员等级: 1=免费 2=Pro 3=Pro+ 4=Ultra")
    private Integer level;

    @Schema(description = "功能权限码列表(JSON数组)")
    private String permissionCodes;

    @Schema(description = "可用大模型ID列表(JSON数组)")
    private String modelIds;

    @Schema(description = "积分消耗折扣(1.0=原价 0.8=8折)")
    private BigDecimal discount;

    @Schema(description = "月度积分额度")
    private Integer monthlyCredits;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
