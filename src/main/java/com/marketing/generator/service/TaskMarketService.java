package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.promotion.CreatePromotionTaskDTO;
import com.marketing.generator.dto.promotion.PromotionAcceptVO;
import com.marketing.generator.dto.promotion.PromotionTaskVO;

/**
 * 任务市场/淘金广场服务
 */
public interface TaskMarketService {

    /**
     * 任务列表（含剩余名额）
     */
    Page<PromotionTaskVO> listTasks(String platform, String settlementType, String keyword, int page, int size);

    /**
     * 任务详情
     */
    PromotionTaskVO getTaskDetail(Long taskId);

    /**
     * 创建任务（扣保证金）
     */
    Long createTask(CreatePromotionTaskDTO dto, Long userId);

    /**
     * 接取任务（校验名额/粉丝数/重复接取）
     */
    void acceptTask(Long taskId, Long userId);

    /**
     * 提交发布内容URL
     */
    void submitContent(Long acceptId, String contentUrl, Long userId);

    /**
     * 我发布的任务
     */
    Page<PromotionTaskVO> myCreatedTasks(Long userId, int page, int size);

    /**
     * 我接取的任务
     */
    Page<PromotionAcceptVO> myAcceptedTasks(Long userId, int page, int size);

    /**
     * 取消任务（状态改为 cancelled）
     */
    void cancelTask(Long taskId, Long userId);

    /**
     * 查看某任务的接取记录（仅任务发布者可查看）
     */
    Page<PromotionAcceptVO> listTaskAccepts(Long taskId, Long userId, int page, int size);

    /**
     * 审核通过接取记录（发布方填写互动量并核定收益）
     */
    void approveAccept(Long acceptId, Integer engagementCount, Long userId);

    /**
     * 驳回接取记录（发布方填写驳回原因）
     */
    void rejectAccept(Long acceptId, String reason, Long userId);

    /**
     * 结算接取记录（发布方确认结算，收益发放到接取人积分账户）
     */
    void settleAccept(Long acceptId, Long userId);
}
