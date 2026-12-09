package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.agent.CreateAgentTaskDTO;
import com.marketing.generator.entity.AgentTask;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * AI Agent 任务服务接口（架构借鉴 AiToEarn Agent 工作流）。
 *
 * <p>7 步工作流：理解需求 → 加载Skills → 执行计划 → 元数据生成 →
 * 媒体生成 → 异步任务处理 → 内容保存 → 发布。</p>
 */
public interface AgentTaskService {

    /**
     * 创建任务并启动 SSE 流式推送。
     *
     * <p>同步创建 agent_task 记录后立即返回 SseEmitter；
     * 7 步工作流在异步线程中执行，通过 emitter 推送 5 种消息类型。</p>
     *
     * @param dto   创建请求（含用户首条消息 prompt）
     * @param userId 当前登录用户ID
     * @return SseEmitter 流式推送句柄（首个事件携带 taskId）
     */
    SseEmitter createAndStream(CreateAgentTaskDTO dto, Long userId);

    /**
     * 重连订阅（B2）：回放已持久化消息；终态任务补发 done 后关闭；
     * 运行中任务注册为额外监听者，继续接收实时事件（同实例）。
     */
    SseEmitter reconnectStream(Long taskId, Long userId);

    /**
     * 用户任务列表（分页）。
     */
    Page<AgentTask> listTasks(Long userId, int page, int size);

    /**
     * 任务详情（校验权限）。
     */
    AgentTask getTask(Long taskId, Long userId);

    /**
     * 执行 Action（如确认执行/跳过/立即发布/修改内容）。
     *
     * @param taskId   任务ID
     * @param actionId 操作ID
     * @param args     操作参数
     * @param userId   当前用户ID
     */
    void executeAction(Long taskId, String actionId, Map<String, Object> args, Long userId);
}
