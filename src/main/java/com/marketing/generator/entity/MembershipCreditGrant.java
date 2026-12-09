package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 会员月度积分发放记录。
 * user_id + grant_month 唯一，保证同一用户同一月份只发放一次。
 */
@Data
@TableName("membership_credit_grant")
@Schema(description = "会员月度积分发放记录")
public class MembershipCreditGrant {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Integer membershipLevel;

    @Schema(description = "发放月份 yyyy-MM")
    private String grantMonth;

    private Integer credits;

    private LocalDateTime createdAt;
}
