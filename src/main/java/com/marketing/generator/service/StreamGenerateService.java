package com.marketing.generator.service;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.integration.llm.LlmMessage;
import com.marketing.generator.integration.llm.LlmResult;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A8 同步流式生成：复用 {@link GenerateFacade#prepareStream} 的权限/计费/任务逻辑，
 * 直接经 {@link LlmDispatchService#streamChat} 网关逐段推送，不进入异步任务队列。
 * <p>
 * 提示词与异步生成共用 {@link PromptComposer}，仅传输方式改为 SSE，避免两个入口输出风格不一致。
 */
@Service
public class StreamGenerateService {

    private static final Logger log = LoggerFactory.getLogger(StreamGenerateService.class);
    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final GenerateFacade generateFacade;
    private final LlmDispatchService llmDispatchService;
    private final GenTaskService genTaskService;
    private final PromptComposer promptComposer;
    private final TaskRefundService taskRefundService;

    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "stream-generate");
        t.setDaemon(true);
        return t;
    });

    public StreamGenerateService(GenerateFacade generateFacade,
                                 LlmDispatchService llmDispatchService,
                                 GenTaskService genTaskService,
                                 PromptComposer promptComposer,
                                 TaskRefundService taskRefundService) {
        this.generateFacade = generateFacade;
        this.llmDispatchService = llmDispatchService;
        this.genTaskService = genTaskService;
        this.promptComposer = promptComposer;
        this.taskRefundService = taskRefundService;
    }

    public SseEmitter stream(GenerateRequest req, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        GenerateFacade.StreamPrep prep = generateFacade.prepareStream(req, userId);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        executor.execute(() -> runStream(req, prep, emitter));
        return emitter;
    }

    /**
     * 执行一次流式生成。公开以便单测直接驱动（生产由 {@link #stream} 异步调用）。
     */
    public void runStream(GenerateRequest req, GenerateFacade.StreamPrep prep, SseEmitter emitter) {
        StringBuilder content = new StringBuilder();
        try {
            send(emitter, "start", Map.of("taskId", String.valueOf(prep.taskId())));
            List<LlmMessage> messages = new ArrayList<>();
            GenerateContext ctx = buildContext(req, prep);
            String[] prompts = promptComposer.compose(ctx);
            messages.add(new LlmMessage("system", prompts[0]));
            messages.add(new LlmMessage("user", prompts[1]));
            LlmResult result = llmDispatchService.streamChat(prep.modelCode(), messages, "generate_stream",
                    delta -> {
                        if (delta == null) {
                            return;
                        }
                        content.append(delta);
                        send(emitter, "delta", Map.of("content", delta));
                    });
            String finalContent = content.length() > 0
                    ? content.toString()
                    : (result == null ? "" : result.content());
            BrandResearchService.Research brandResearch = prep.brandResearch() == null
                    ? BrandResearchService.Research.EMPTY
                    : prep.brandResearch();
            GenerateResult genResult = GenerateResult.builder()
                    .platform(req.getPlatform())
                    .content(finalContent)
                    .brandSearchUsed(brandResearch.used())
                    .brandSearchSources(brandResearch.sources())
                    .build();
            genTaskService.markSuccess(prep.taskId(), genResult);
            Map<String, Object> done = new LinkedHashMap<>();
            done.put("taskId", String.valueOf(prep.taskId()));
            done.put("content", finalContent == null ? "" : finalContent);
            done.put("brandSearchUsed", brandResearch.used());
            done.put("brandSearchSources", brandResearch.sources());
            send(emitter, "done", done);
            emitter.complete();
        } catch (Exception e) {
            log.warn("[A8] 流式生成失败 taskId={}: {}", prep.taskId(), e.getMessage());
            try {
                genTaskService.markFailed(prep.taskId(), e.getMessage());
            } catch (Exception ignore) {
                log.debug("标记流式任务失败时异常: {}", ignore.getMessage());
            }
            try {
                taskRefundService.refundTask(prep.taskId(), prep.userId(), "流式生成失败");
            } catch (Exception refundError) {
                log.warn("流式生成退款异常 taskId={}: {}", prep.taskId(), refundError.getMessage());
            }
            send(emitter, "error",
                    Map.of("message", e.getMessage() == null ? "生成失败" : e.getMessage()));
            emitter.complete();
        }
    }

    /**
     * 构造与异步生成一致的上下文：品牌档案（含联网调研）、平台、频道与用户补充要求。
     * 热点分析与案例检索不在流式链路内执行，避免流式首包延迟，但平台/频道提示词完全一致。
     */
    private GenerateContext buildContext(GenerateRequest req, GenerateFacade.StreamPrep prep) {
        GenerateContext ctx = new GenerateContext();
        ctx.setBrand(req.getBrand());
        ctx.setBrandContext(req.getBrandContext());
        ctx.setPlatform(req.getPlatform());
        ctx.setChannel(req.getChannel());
        ctx.setTaskType(req.getTaskType());
        ctx.setHotTopic(req.getHotTopic());
        ctx.setUserPrompt(req.getUserPrompt());
        ctx.setUserId(prep.userId());
        ctx.setLlmModel(prep.modelCode());
        ctx.setTaskId(prep.taskId());
        ctx.setFormattedHot("");
        ctx.setHotAnalysis("");
        ctx.setCases(List.of());
        return ctx;
    }

    private void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event()
                    .name(event)
                    .data(data, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            // 客户端断开时不再中断模型调用，仅记录日志
            log.debug("[A8] SSE 推送失败 event={}: {}", event, e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
