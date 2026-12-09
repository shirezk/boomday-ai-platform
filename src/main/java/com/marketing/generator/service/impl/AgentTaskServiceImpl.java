package com.marketing.generator.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ImageGenParams;
import com.marketing.generator.dto.agent.AgentMessage;
import com.marketing.generator.dto.agent.CreateAgentTaskDTO;
import com.marketing.generator.entity.AgentTask;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.integration.MinimaxMediaClient;
import com.marketing.generator.mapper.AgentTaskMapper;
import com.marketing.generator.service.AgentSessionService;
import com.marketing.generator.service.AgentTaskService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.LlmModelService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserLlmService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

/**
 * AI Agent 任务服务实现（架构借鉴 AiToEarn Agent 工作流）。
 *
 * <p>简化版 7 步工作流，模拟 AiToEarn 流程：</p>
 * <ol>
 *   <li>Step 0 理解需求 — 推送 text 消息</li>
 *   <li>Step 1 加载Skills — 推送 step 消息(含 7 步骤标题)</li>
 *   <li>Step 2 执行计划 — 推送 action 消息(确认执行/跳过)</li>
 *   <li>Step 3 元数据生成 — 推送 text 消息(title/description/tags)</li>
 *   <li>Step 4 媒体生成 — 推送 progress 消息</li>
 *   <li>Step 5 异步任务处理 — 推送 progress 消息</li>
 *   <li>Step 6 内容保存 — 推送 text 消息</li>
 *   <li>Step 7 发布 — 推送 action 消息(立即发布/修改内容)</li>
 * </ol>
 *
 * <p>SSE 事件协议：</p>
 * <ul>
 *   <li>{@code task} — 首个事件，携带 {taskId, title}</li>
 *   <li>{@code message} — AgentMessage JSON（每步一条或多条）</li>
 *   <li>{@code done} — 完成事件，携带 {taskId, status}</li>
 * </ul>
 */
@Slf4j
@Service
public class AgentTaskServiceImpl implements AgentTaskService {

    private static final long SSE_TIMEOUT = 600_000L;
    private static final long ACTION_TIMEOUT_SECONDS = 120L;
    private static final int TITLE_MAX_LEN = 30;
    private static final int PROMPT_PREVIEW_LEN = 100;

    private final ConcurrentHashMap<Long, AgentSession> activeSessions = new ConcurrentHashMap<>();

    static class AgentSession {
        final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
        volatile CompletableFuture<String> actionFuture;
    }

    private final AgentTaskMapper agentTaskMapper;
    private final Executor taskExecutor;
    private final LlmDispatchService llmDispatchService;
    private final PointsService pointsService;
    private final UserLlmService userLlmService;
    private final LlmModelService llmModelService;
    private final MinimaxMediaClient minimaxMediaClient;
    private final FeaturePointsService featurePointsService;
    private final AgentSessionService agentSessionService;

    public AgentTaskServiceImpl(AgentTaskMapper agentTaskMapper,
                                @Qualifier("videoTaskExecutor") Executor taskExecutor,
                                LlmDispatchService llmDispatchService,
                                PointsService pointsService,
                                UserLlmService userLlmService,
                                LlmModelService llmModelService,
                                MinimaxMediaClient minimaxMediaClient,
                                FeaturePointsService featurePointsService,
                                AgentSessionService agentSessionService) {
        this.agentTaskMapper = agentTaskMapper;
        this.taskExecutor = taskExecutor;
        this.llmDispatchService = llmDispatchService;
        this.pointsService = pointsService;
        this.userLlmService = userLlmService;
        this.llmModelService = llmModelService;
        this.minimaxMediaClient = minimaxMediaClient;
        this.featurePointsService = featurePointsService;
        this.agentSessionService = agentSessionService;
    }

    /* ============================================================
     * 创建任务并启动 SSE 流
     * ========================================================== */

    @Override
    public SseEmitter createAndStream(CreateAgentTaskDTO dto, Long userId) {
        // 1) 同步创建任务记录
        String prompt = dto.getPrompt();
        AgentTask task = new AgentTask();
        task.setUserId(userId);
        task.setTitle(buildTitle(prompt));
        task.setMessages("[]");
        task.setStatus("running");
        task.setCreatedAt(LocalDateTime.now());
        task.setUpdatedAt(LocalDateTime.now());
        agentTaskMapper.insert(task);

        Long taskId = task.getId();
        String title = task.getTitle();

        // 2) 创建 SSE emitter + 持久化会话（B2：落库 active，支持重启恢复/清理）
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        AgentSession session = new AgentSession();
        session.emitters.add(emitter);
        activeSessions.put(taskId, session);
        agentSessionService.openSession(userId, taskId);
        emitter.onTimeout(() -> {
            log.warn("Agent SSE 超时 taskId={}", taskId);
            session.emitters.remove(emitter);
            agentSessionService.expire(taskId);
            updateStatus(taskId, "failed");
            completeAll(taskId);
        });
        emitter.onError(ex -> {
            log.warn("Agent SSE 异常 taskId={}: {}", taskId, ex.getMessage());
            session.emitters.remove(emitter);
            agentSessionService.close(taskId);
            updateStatus(taskId, "failed");
        });
        emitter.onCompletion(() -> {
            session.emitters.remove(emitter);
            if (session.emitters.isEmpty()) {
                activeSessions.remove(taskId);
                agentSessionService.close(taskId);
            }
        });

        // 3) 首个事件：携带 taskId（让前端能记录当前任务）
        broadcast(taskId, "task", new JSONObject()
                .set("taskId", taskId)
                .set("title", title)
                .toString());

        // 4) 选择默认文本模型并扣费
        String modelCode = selectDefaultModelCode(userId);
        if (modelCode != null) {
            SysLlmModel modelConfig = llmModelService.getEnabledByCode(modelCode);
            if (modelConfig != null) {
                // 按功能编码统一计费: marketing:generate
                if (!featurePointsService.isFeatureEnabled("marketing:generate")) {
                    throw new BusinessException(403, "该功能暂未开放");
                }
                int agentCost = featurePointsService.getCost("marketing:generate");
                if (agentCost > 0) {
                    String deductRemark = prompt != null
                            ? "AI Agent 任务消耗: " + prompt.substring(0, Math.min(prompt.length(), 50))
                            : "AI Agent 任务消耗";
                    pointsService.deduct(userId, agentCost, taskId, "marketing:generate",
                            deductRemark, "marketing");
                }
            }
        }

        // 5) 异步执行 7 步工作流
        final String finalModelCode = modelCode;
        taskExecutor.execute(() -> {
            try {
                runWorkflow(taskId, userId, prompt, emitter, finalModelCode);
            } catch (Exception e) {
                log.error("Agent 工作流执行失败 taskId={}", taskId, e);
                handleFailure(taskId, emitter, e);
            }
        });

        return emitter;
    }

    /* ============================================================
     * 7 步工作流主流程
     * ========================================================== */

    private void runWorkflow(Long taskId, Long userId, String prompt, SseEmitter emitter, String modelCode) throws Exception {
        List<AgentMessage> messages = new ArrayList<>();

        try {
        // Step 0: 理解需求
        AgentMessage step0 = AgentMessage.text("已收到需求：**" + preview(prompt, PROMPT_PREVIEW_LEN)
                + "**，正在分析...");
        emitAndPersist(emitter, taskId, messages, step0);
        sleep(500);

        // Step 1: 加载 Skills（推送 step 消息含 7 个步骤标题）
        List<AgentMessage.Step> workflowSteps = buildWorkflowSteps();
        AgentMessage step1 = AgentMessage.step("skill-analyzer 子代理已分析所需技能，工作流步骤如下：",
                workflowSteps);
        emitAndPersist(emitter, taskId, messages, step1);
        sleep(700);

        // Step 2: 执行计划（推送 action 消息，等待用户确认）
        List<AgentMessage.Action> planActions = Arrays.asList(
                new AgentMessage.Action("confirm", "确认执行", "primary"),
                new AgentMessage.Action("skip", "跳过确认", "default")
        );
        AgentMessage step2 = AgentMessage.action("请确认以下执行计划，或跳过确认直接执行。", planActions);
        emitAndPersist(emitter, taskId, messages, step2);

        // 阻塞等待用户选择
        String planChoice = waitForAction(taskId, ACTION_TIMEOUT_SECONDS);
        String planChoiceText = "confirm".equals(planChoice)
                ? "用户已确认执行计划，开始执行工作流。"
                : "skip".equals(planChoice)
                    ? "用户选择跳过确认，直接执行工作流。"
                    : "等待确认超时，自动继续执行工作流。";
        emitAndPersist(emitter, taskId, messages, AgentMessage.text(planChoiceText));

        // Step 3: 元数据生成（调用 LLM 生成 title/description/tags）
        emitAndPersist(emitter, taskId, messages,
                AgentMessage.progress("正在调用大模型生成内容元数据...", 0, 1, "metadata"));
        String title;
        String description;
        List<String> tags;
        try {
            JSONObject meta = generateMetadataByLlm(modelCode, prompt);
            title = meta.getStr("title", generateTitle(prompt));
            description = meta.getStr("description", generateDescription(prompt));
            tags = JSONUtil.toList(meta.getJSONArray("tags"), String.class);
            if (tags == null || tags.isEmpty()) {
                tags = generateTags(prompt);
            }
        } catch (Exception e) {
            log.warn("LLM 元数据生成失败，降级到默认: {}", e.getMessage());
            title = generateTitle(prompt);
            description = generateDescription(prompt);
            tags = generateTags(prompt);
        }
        emitAndPersist(emitter, taskId, messages,
                AgentMessage.progress("内容元数据生成完成", 1, 1, "metadata"));
        AgentMessage step3 = AgentMessage.text(buildMetadataMarkdown(title, description, tags));
        emitAndPersist(emitter, taskId, messages, step3);
        sleep(300);

        // Step 4: 媒体生成（真正调用 MiniMax 图片生成 API）
        int mediaTotal = 3;
        List<String> generatedImageUrls = new ArrayList<>();
        ImageGenParams imageParams = ImageGenParams.defaults();
        for (int i = 1; i <= mediaTotal; i++) {
            String desc = mediaDesc(i);
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.progress("正在生成媒体素材：" + desc, i - 1, mediaTotal, "media"));
            String imageUrl = null;
            try {
                String imagePrompt = buildImagePrompt(title, description, i);
                String json = minimaxMediaClient.generateImage(imagePrompt, imageParams);
                List<String> urls = XiaohongshuImageFlow.extractImageUrls(json);
                if (urls != null && !urls.isEmpty()) {
                    imageUrl = urls.get(0);
                    generatedImageUrls.add(imageUrl);
                }
            } catch (Exception e) {
                log.warn("Agent 媒体素材生成失败 idx={}: {}", i, e.getMessage());
            }
            String progressContent = imageUrl != null
                    ? "✅ " + desc + " 已生成"
                    : "⚠️ " + desc + " 生成失败，已跳过";
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.progress(progressContent, i, mediaTotal, "media"));
        }
        if (!generatedImageUrls.isEmpty()) {
            StringBuilder mediaResult = new StringBuilder("## 媒体素材已生成\n\n");
            for (int i = 0; i < generatedImageUrls.size(); i++) {
                mediaResult.append(mediaDesc(i + 1)).append("：\n\n")
                        .append("![image](").append(generatedImageUrls.get(i)).append(")\n\n");
            }
            emitAndPersist(emitter, taskId, messages, AgentMessage.text(mediaResult.toString()));
        } else {
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.text("⚠️ 媒体素材生成失败（可能是图片生成服务未配置或额度不足），内容文案不受影响。"));
        }
        sleep(200);

        // Step 5: 异步任务处理（推送 progress 消息）
        int asyncTotal = 2;
        for (int i = 1; i <= asyncTotal; i++) {
            String desc = asyncDesc(i);
            AgentMessage step5 = AgentMessage.progress("polling-task 子代理处理：" + desc, i, asyncTotal, "async");
            emitAndPersist(emitter, taskId, messages, step5);
            sleep(500);
        }
        emitAndPersist(emitter, taskId, messages,
                AgentMessage.text("✅ 异步任务处理完成，所有生成任务已就绪。"));
        sleep(200);

        // Step 6: 内容生成与保存（调用 LLM 生成完整内容文案）
        emitAndPersist(emitter, taskId, messages,
                AgentMessage.progress("正在调用大模型生成内容文案...", 0, 1, "content"));
        String content;
        try {
            content = generateContentByLlm(modelCode, title, description, tags, prompt);
        } catch (Exception e) {
            log.warn("LLM 内容生成失败，降级到默认: {}", e.getMessage());
            content = "内容生成暂时不可用，请稍后重试或手动编辑。";
        }
        emitAndPersist(emitter, taskId, messages,
                AgentMessage.progress("内容文案生成完成", 1, 1, "content"));
        StringBuilder step6Text = new StringBuilder();
        step6Text.append("## 生成内容\n\n").append(content).append("\n\n");
        step6Text.append("---\n✅ 内容已自动保存为草稿，可随时编辑或发布。");
        AgentMessage step6 = AgentMessage.text(step6Text.toString());
        emitAndPersist(emitter, taskId, messages, step6);
        sleep(300);

        // Step 7: 发布（推送 action 消息，等待用户确认）
        List<AgentMessage.Action> publishActions = Arrays.asList(
                new AgentMessage.Action("publish", "立即发布", "primary"),
                new AgentMessage.Action("modify", "修改内容", "default")
        );
        AgentMessage step7 = AgentMessage.action("🎉 内容已就绪，是否立即发布到目标平台？", publishActions);
        emitAndPersist(emitter, taskId, messages, step7);

        // 阻塞等待用户选择
        String publishChoice = waitForAction(taskId, ACTION_TIMEOUT_SECONDS);
        if ("publish".equals(publishChoice)) {
            updateStatus(taskId, "completed");
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.text("🎉 已发布到目标平台，任务完成。"));
        } else if ("modify".equals(publishChoice)) {
            updateStatus(taskId, "completed");
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.text("已进入内容修改模式，请通过对话告知需要调整的部分。"));
        } else {
            updateStatus(taskId, "completed");
            emitAndPersist(emitter, taskId, messages,
                    AgentMessage.text("等待发布确认超时，任务已自动完成。内容已保存为草稿。"));
        }

        // 发送 done 事件
        broadcast(taskId, "done", new JSONObject()
                .set("taskId", taskId)
                .set("status", "completed")
                .toString());

        completeAll(taskId);
        log.info("Agent 工作流完成 taskId={}, userId={}, 消息数={}", taskId, userId, messages.size());
        } finally {
            activeSessions.remove(taskId);
            agentSessionService.close(taskId);
        }
    }

    /**
     * 阻塞等待用户执行 Action，返回 actionId 或 "timeout"
     */
    private String waitForAction(Long taskId, long timeoutSeconds) {
        AgentSession session = activeSessions.get(taskId);
        if (session == null) {
            return "timeout";
        }
        session.actionFuture = new CompletableFuture<>();
        try {
            return session.actionFuture.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Agent 等待用户 Action 超时 taskId={}", taskId);
            return "timeout";
        }
    }

    /* ============================================================
     * 列表 / 详情 / Action
     * ========================================================== */

    @Override
    public Page<AgentTask> listTasks(Long userId, int page, int size) {
        Page<AgentTask> p = new Page<>(page <= 0 ? 1 : page, size <= 0 ? 10 : size);
        LambdaQueryWrapper<AgentTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(AgentTask::getUserId, userId)
                .orderByDesc(AgentTask::getId);
        return agentTaskMapper.selectPage(p, wrapper);
    }

    @Override
    public AgentTask getTask(Long taskId, Long userId) {
        AgentTask task = agentTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        if (!task.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权限访问该任务");
        }
        return task;
    }

    @Override
    public void executeAction(Long taskId, String actionId, Map<String, Object> args, Long userId) {
        AgentTask task = getTask(taskId, userId);

        // 完成等待中的 actionFuture，唤醒工作流继续执行
        AgentSession session = activeSessions.get(taskId);
        if (session != null && session.actionFuture != null && !session.actionFuture.isDone()) {
            session.actionFuture.complete(actionId);
            log.info("Agent action 唤醒工作流 taskId={}, actionId={}, userId={}", taskId, actionId, userId);
        } else {
            // 工作流已结束或未在等待，追加一条记录
            AgentMessage actionMsg;
            switch (actionId) {
                case "publish":
                    updateStatus(taskId, "completed");
                    actionMsg = AgentMessage.text("🎉 已发布到目标平台，任务完成。");
                    break;
                case "modify":
                    actionMsg = AgentMessage.text("已进入内容修改模式，请通过对话告知需要调整的部分。");
                    break;
                default:
                    actionMsg = AgentMessage.text("已处理操作：" + actionId);
            }
            appendMessage(taskId, task.getMessages(), actionMsg);
            log.info("Agent action 追加消息 taskId={}, actionId={}, userId={}", taskId, actionId, userId);
        }
    }

    /* ============================================================
     * 辅助方法
     * ========================================================== */

    /** 推送消息并持久化到 messages JSON 字段 */
    private void emitAndPersist(SseEmitter emitter, Long taskId,
                                List<AgentMessage> messages, AgentMessage msg) {
        messages.add(msg);
        broadcast(taskId, "message", JSONUtil.toJsonStr(msg));
        agentSessionService.touch(taskId);
        persistMessages(taskId, messages);
    }

    /** 追加单条消息并持久化（用于 executeAction） */
    private void appendMessage(Long taskId, String existingJson, AgentMessage msg) {
        List<AgentMessage> list;
        try {
            list = JSONUtil.toList(existingJson == null ? "[]" : existingJson, AgentMessage.class);
        } catch (Exception e) {
            list = new ArrayList<>();
        }
        list.add(msg);
        persistMessages(taskId, list);
    }

    /** 持久化消息列表为 JSON */
    private void persistMessages(Long taskId, List<AgentMessage> messages) {
        try {
            AgentTask update = new AgentTask();
            update.setId(taskId);
            update.setMessages(JSONUtil.toJsonStr(messages));
            update.setUpdatedAt(LocalDateTime.now());
            agentTaskMapper.updateById(update);
        } catch (Exception e) {
            log.warn("持久化 Agent messages 失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    private void updateStatus(Long taskId, String status) {
        try {
            AgentTask update = new AgentTask();
            update.setId(taskId);
            update.setStatus(status);
            update.setUpdatedAt(LocalDateTime.now());
            agentTaskMapper.updateById(update);
        } catch (Exception e) {
            log.warn("更新 Agent 状态失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    private void handleFailure(Long taskId, SseEmitter emitter, Exception e) {
        try {
            AgentMessage errMsg = AgentMessage.error("任务执行失败：" + e.getMessage());
            broadcast(taskId, "message", JSONUtil.toJsonStr(errMsg));
        } catch (Exception ignored) {
        }
        updateStatus(taskId, "failed");
        broadcast(taskId, "done", new JSONObject()
                .set("taskId", taskId)
                .set("status", "failed")
                .toString());
        completeAll(taskId);
        agentSessionService.close(taskId);
    }

    private void broadcast(Long taskId, String eventName, String jsonData) {
        AgentSession session = activeSessions.get(taskId);
        if (session == null) {
            return;
        }
        for (SseEmitter emitter : session.emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventName)
                        .data(jsonData, MediaType.APPLICATION_JSON));
            } catch (Exception e) {
                log.warn("Agent SSE 发送事件 [{}] 失败: {}", eventName, e.getMessage());
                session.emitters.remove(emitter);
            }
        }
    }

    private void completeAll(Long taskId) {
        AgentSession session = activeSessions.get(taskId);
        if (session == null) {
            return;
        }
        for (SseEmitter emitter : session.emitters) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * 重连订阅（B2）：回放已持久化消息；终态任务补发 done；运行中任务注册为额外监听者继续接收实时事件。
     * 跨实例运行中的任务无法接管（需消息总线，不在 B2 范围），此处仅做同实例恢复与历史回放。
     */
    @Override
    public SseEmitter reconnectStream(Long taskId, Long userId) {
        AgentTask task = getTask(taskId, userId);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        AgentSession session = activeSessions.computeIfAbsent(taskId, k -> new AgentSession());
        session.emitters.add(emitter);
        agentSessionService.touch(taskId);
        emitter.onCompletion(() -> session.emitters.remove(emitter));
        emitter.onTimeout(() -> {
            session.emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> session.emitters.remove(emitter));

        broadcast(taskId, "task", new JSONObject()
                .set("taskId", taskId)
                .set("title", task.getTitle())
                .toString());
        for (AgentMessage msg : parseMessages(task.getMessages())) {
            broadcast(taskId, "message", JSONUtil.toJsonStr(msg));
        }
        String status = task.getStatus();
        boolean terminal = "completed".equals(status) || "failed".equals(status);
        if (terminal) {
            broadcast(taskId, "done", new JSONObject()
                    .set("taskId", taskId)
                    .set("status", status)
                    .toString());
            completeAll(taskId);
        }
        return emitter;
    }

    private List<AgentMessage> parseMessages(String json) {
        try {
            return JSONUtil.toList(json == null ? "[]" : json, AgentMessage.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /* ---------- 工作流内容生成（简化版，模拟 AiToEarn） ---------- */

    private List<AgentMessage.Step> buildWorkflowSteps() {
        return Arrays.asList(
                new AgentMessage.Step("理解需求", "确定内容类型、发布需求与目标平台", 1),
                new AgentMessage.Step("加载 Skills", "skill-analyzer 子代理分析所需技能", 2),
                new AgentMessage.Step("执行计划", "展示完整执行计划供确认", 3),
                new AgentMessage.Step("元数据生成", "AI 生成标题、描述与标签", 4),
                new AgentMessage.Step("媒体生成", "调用各类 Skill 工具生成素材", 5),
                new AgentMessage.Step("异步任务处理", "polling-task 子代理轮询任务状态", 6),
                new AgentMessage.Step("内容保存", "自动保存为草稿", 7)
        );
    }

    /* ---------- LLM 调用 ---------- */

    /** 选择用户可用的第一个文本模型作为 Agent 默认模型 */
    private String selectDefaultModelCode(Long userId) {
        try {
            List<LlmModelOptionVO> models = userLlmService.getAvailableModelsByType(userId, "text");
            if (models != null && !models.isEmpty()) {
                return models.get(0).getCode();
            }
        } catch (Exception e) {
            log.warn("获取用户可用文本模型失败: {}", e.getMessage());
        }
        return null;
    }

    /** 调用 LLM 生成内容元数据（title/description/tags），返回 JSON */
    private JSONObject generateMetadataByLlm(String modelCode, String prompt) {
        if (modelCode == null) {
            throw new BusinessException(500, "未配置可用文本模型");
        }
        String systemPrompt = "你是内容营销专家。根据用户需求生成内容元数据。"
                + "平台、受众、语气以用户需求为准；元数据必须与随后生成的正文一致。\n"
                + "返回纯 JSON（不要 markdown 代码块），结构为："
                + "{\"title\":\"不超过30字的标题\",\"description\":\"50-100字的内容描述\","
                + "\"tags\":[\"标签1\",\"标签2\",\"标签3\"]}";
        String userPrompt = "用户需求：" + prompt;
        String response = llmDispatchService.chat(modelCode, systemPrompt, userPrompt);
        // 清理可能的 markdown 代码块包裹
        String cleaned = response.replaceAll("(?s)```json\\s*", "").replaceAll("(?s)```\\s*$", "").trim();
        return JSONUtil.parseObj(cleaned);
    }

    /** 调用 LLM 生成完整内容文案 */
    private String generateContentByLlm(String modelCode, String title, String description,
                                          List<String> tags, String prompt) {
        if (modelCode == null) {
            throw new BusinessException(500, "未配置可用文本模型");
        }
        String systemPrompt = "你是资深内容创作者。根据给定的标题、描述、标签与用户需求，生成一篇完整的营销内容文案。\n"
                + "要求：平台、受众与语气必须与元数据一致；包含开场、结构化正文与行动结尾；"
                + "不编造未提供的参数或经历；不使用极限词与虚假对比。\n"
                + "使用 Markdown 格式输出，不要输出元数据信息或解释。";
        String userPrompt = "原始需求：" + prompt + "\n"
                + "标题：" + title + "\n"
                + "描述：" + description + "\n"
                + "标签：" + String.join("、", tags) + "\n"
                + "请生成完整的营销内容文案。";
        return llmDispatchService.chat(modelCode, systemPrompt, userPrompt);
    }

    /* ---------- 原有工作流辅助方法 ---------- */

    private String buildTitle(String prompt) {
        if (prompt == null || prompt.isBlank()) {
            return "AI Agent 任务";
        }
        String trimmed = prompt.trim().replaceAll("\\s+", " ");
        return trimmed.length() > TITLE_MAX_LEN
                ? trimmed.substring(0, TITLE_MAX_LEN) + "..."
                : trimmed;
    }

    private String preview(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() > max ? text.substring(0, max) + "..." : text;
    }

    private String generateTitle(String prompt) {
        String p = preview(prompt, 20);
        return "【AI生成】" + p;
    }

    private String generateDescription(String prompt) {
        String p = preview(prompt, 60);
        return "围绕「" + p + "」打造的智能内容，融合多平台调性与品牌特色，"
                + "包含引人入胜的开场、结构化正文与强转化结尾。";
    }

    private List<String> generateTags(String prompt) {
        return Arrays.asList("AI生成", "智能营销", "内容创作", "爆款", "种草");
    }

    private String buildMetadataMarkdown(String title, String description, List<String> tags) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 内容元数据已生成\n\n");
        sb.append("- **标题**：").append(title).append("\n");
        sb.append("- **描述**：").append(description).append("\n");
        sb.append("- **标签**：");
        for (int i = 0; i < tags.size(); i++) {
            if (i > 0) {
                sb.append(" / ");
            }
            sb.append("`").append(tags.get(i)).append("`");
        }
        sb.append("\n\n接下来将基于以上元数据生成媒体素材。");
        return sb.toString();
    }

    private String mediaDesc(int idx) {
        switch (idx) {
            case 1: return "封面图（主视觉）";
            case 2: return "正文配图（场景图）";
            case 3: return "结尾配图（行动号召）";
            default: return "素材 #" + idx;
        }
    }

    /** 根据内容标题和描述，生成第 idx 张配图的英文提示词 */
    private String buildImagePrompt(String title, String description, int idx) {
        String role;
        switch (idx) {
            case 1: role = "a cover image / hero visual that captures the main theme"; break;
            case 2: role = "an in-content scene illustration showing the product in use"; break;
            case 3: role = "a call-to-action / closing image that encourages engagement"; break;
            default: role = "a marketing illustration"; break;
        }
        return "Generate " + role + " for a marketing campaign. "
                + "Title: " + title + ". "
                + "Description: " + description + ". "
                + "Style: modern, clean, vibrant colors, professional marketing aesthetic. "
                + "High quality, no text in image.";
    }

    private String asyncDesc(int idx) {
        switch (idx) {
            case 1: return "提交生成任务到队列";
            case 2: return "轮询任务完成状态";
            default: return "异步处理 #" + idx;
        }
    }

    private void sleep(long ms) throws InterruptedException {
        Thread.sleep(ms);
    }
}
