package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.PointsEstimateDTO;
import com.marketing.generator.dto.PointsEstimateVO;
import com.marketing.generator.dto.PointsLogPageQuery;
import com.marketing.generator.dto.PointsLogVO;

public interface PointsService {

    void recharge(Long userId, int amount, String remark);

    void recharge(Long userId, int amount, String remark, Long orderId, String module);

    void deduct(Long userId, int amount, Long taskId, String llmModel, String remark);

    void deduct(Long userId, int amount, Long taskId, String llmModel, String remark, String module);

    /**
     * 扣减积分并返回实扣数量（含会员折扣），用于失败退款时按实扣金额原路退回。
     */
    int deductWithActual(Long userId, int amount, Long taskId, String llmModel, String remark, String module);

    /**
     * 预览会员折扣后的实扣积分，不扣费；用于报价展示。
     */
    int previewActualAmount(Long userId, int amount);

    /**
     * 按指定数量精确扣减，不叠加会员折扣。
     * 用于任务市场预算冻结等金额必须与登记值一致的场景。
     */
    void deductExact(Long userId, int amount, Long taskId, String remark, String module);

    Integer getBalance(Long userId);

    Page<PointsLogVO> pageLog(PointsLogPageQuery query);

    PointsEstimateVO estimateCost(PointsEstimateDTO dto);
}
