package com.marketing.generator.dto;

import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.SysUser;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "用户会员信息")
public class MembershipInfoVO {

    @Schema(description = "会员等级: 1=免费 2=专业 3=企业")
    private Integer level;

    @Schema(description = "等级名称")
    private String levelName;

    @Schema(description = "会员到期时间")
    private LocalDateTime expire;

    @Schema(description = "是否已过期")
    private Boolean expired;

    @Schema(description = "月度积分额度")
    private Integer monthlyCredits;

    @Schema(description = "积分消耗折扣")
    private Double discount;

    @Schema(description = "功能权益列表")
    private List<String> features;

    @Schema(description = "当前积分余额")
    private Integer balance;

    @Schema(description = "累计消耗积分")
    private Integer totalConsumed;

    @Schema(description = "等级描述")
    private String description;

    public static MembershipInfoVO of(SysUser user, Membership membership, Integer balance) {
        MembershipInfoVO vo = new MembershipInfoVO();
        Integer level = (user != null && user.getMembershipLevel() != null) ? user.getMembershipLevel() : 1;
        vo.setLevel(level);
        if (membership != null) {
            vo.setLevelName(membership.getName());
            vo.setMonthlyCredits(membership.getMonthlyCredits());
            vo.setDiscount(membership.getDiscount());
            vo.setDescription(membership.getDescription());
        } else {
            vo.setLevelName("免费版");
            vo.setMonthlyCredits(0);
            vo.setDiscount(1.0);
        }
        vo.setExpire(user != null ? user.getMembershipExpire() : null);
        LocalDateTime now = LocalDateTime.now();
        vo.setExpired(vo.getExpire() == null ? (level != null && level > 1) : vo.getExpire().isBefore(now));
        vo.setBalance(balance != null ? balance : 0);
        vo.setTotalConsumed(user != null && user.getTotalCreditConsumed() != null ? user.getTotalCreditConsumed() : 0);
        return vo;
    }
}
