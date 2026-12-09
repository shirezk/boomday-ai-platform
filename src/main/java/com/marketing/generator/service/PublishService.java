package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.dto.publish.PublishFlowVO;

/**
 * 多平台发布服务
 * <p>
 * 负责创建发布流、执行发布（调用 AiToEarn）、查询状态与列表。
 */
public interface PublishService {

    /**
     * 创建发布流（保存正文/媒体/平台/定时时间，初始化各平台 publish_record）。
     * <p>
     * 创建时会执行审核门禁：自动通过 -> audit_status=passed；需人工复核 -> pending；
     * 命中违规 -> 直接抛出 400，不落库。
     *
     * @param dto    发布请求
     * @param userId 用户ID
     * @return 发布流ID
     */
    Long createPublish(CreatePublishDTO dto, Long userId);

    /**
     * 创建发布流，并关联生成任务（用于模板/品牌归因）。
     */
    Long createPublish(CreatePublishDTO dto, Long userId, Long genTaskId);

    /**
     * 手动执行/重试发布流。会原子领取，避免与调度器重复执行。
     *
     * @param flowId 发布流ID
     * @param userId 用户ID
     */
    void executePublish(Long flowId, Long userId);

    /**
     * 调度器入口：领取到期的发布流并执行，同时恢复过期租约（轮询/重试）。
     *
     * @return 本次处理的发布流数量
     */
    int executeDuePublishes();

    /**
     * 查询发布状态（含各平台记录）。
     */
    PublishFlowVO getStatus(Long flowId, Long userId);

    /**
     * 发布列表（按创建时间倒序）。
     */
    Page<PublishFlowVO> listPublishes(Long userId, int page, int size);

    /**
     * 管理端待复核发布分页。
     */
    Page<PublishFlowVO> pageAuditQueue(String auditStatus, int page, int size);

    /**
     * 管理端复核发布内容：passed 允许调度器领取，rejected 禁止发布。
     */
    void reviewAudit(Long flowId, String result, String remark, Long reviewerId);

    /**
     * 取消发布流：仅尚未开始执行（pending / paused）的发布流可取消。
     */
    void cancelPublish(Long flowId, Long userId);

    /**
     * 按生成任务取消关联发布流，供任务历史页“取消任务”使用。
     * 返回 true 表示找到并取消了发布流。
     */
    boolean cancelByTaskId(Long taskId, Long userId);

    /**
     * 暂停发布流：pending -> paused，调度器不再领取。
     */
    void pausePublish(Long flowId, Long userId);

    /**
     * 恢复发布流：paused -> pending，可重新被调度器领取或手动执行。
     */
    void resumePublish(Long flowId, Long userId);

    /**
     * 复制发布流：以原发布流的内容/平台/账号/定时时间创建一条新的待审核发布流，返回新发布流ID。
     */
    Long copyPublish(Long flowId, Long userId);
}
