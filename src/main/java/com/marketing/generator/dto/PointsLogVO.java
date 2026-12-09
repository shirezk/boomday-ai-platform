package com.marketing.generator.dto;

import com.marketing.generator.entity.SysPointsLog;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "积分流水视图")
public class PointsLogVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "用户ID", example = "1")
    private Long userId;

    @Schema(description = "变动金额(正=充值,负=消耗)", example = "100")
    private Integer changeAmount;

    @Schema(description = "变动后余额", example = "200")
    private Integer balanceAfter;

    @Schema(description = "类型: recharge/consume", example = "recharge")
    private String type;

    @Schema(description = "关联任务ID", example = "1")
    private Long refTaskId;

    @Schema(description = "关联模型编码", example = "deepseek")
    private String refLlmModel;

    @Schema(description = "关联订单ID", example = "1")
    private Long orderId;

    @Schema(description = "消耗所属模块", example = "marketing")
    private String module;

    @Schema(description = "备注", example = "管理员手动充值")
    private String remark;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    public static PointsLogVO from(SysPointsLog entity) {
        PointsLogVO vo = new PointsLogVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setChangeAmount(entity.getChangeAmount());
        vo.setBalanceAfter(entity.getBalanceAfter());
        vo.setType(entity.getType());
        vo.setRefTaskId(entity.getRefTaskId());
        vo.setRefLlmModel(entity.getRefLlmModel());
        vo.setOrderId(entity.getOrderId());
        vo.setModule(entity.getModule());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }
}
