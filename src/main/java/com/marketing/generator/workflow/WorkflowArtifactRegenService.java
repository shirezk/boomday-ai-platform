package com.marketing.generator.workflow;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.WorkflowArtifactMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.service.LlmDispatchService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.VideoAgentService;
import com.marketing.generator.integration.MimoClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 单个产物重新生成：只重跑该产物的提示词与参数，不影响同步骤其他产物。
 * 产物 meta 中保存了生成参数；缺少参数时由调用方回退为整步重跑。
 */
@Slf4j
@Service
public class WorkflowArtifactRegenService {

    private static final long POLL_INTERVAL_MS = 5_000L;
    private static final long VIDEO_TIMEOUT_MS = 10 * 60 * 1000L;

    private final WorkflowArtifactService artifactService;
    private final WorkflowArtifactMapper artifactMapper;
    private final WorkflowRunMapper runMapper;
    private final WorkflowStepRunMapper stepMapper;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;
    private final ImageDispatchService imageDispatchService;
    private final LlmDispatchService llmDispatchService;
    private final VideoAgentService videoAgentService;
    private final MimoClient mimoClient;
    private final WorkflowModelResolver modelResolver;
    private final WorkflowTemplateRegistry registry;
    private final WorkflowEventService eventService;
    private final SysLlmModelMapper modelMapper;
    private final Executor executor;

    public WorkflowArtifactRegenService(WorkflowArtifactService artifactService,
                                        WorkflowArtifactMapper artifactMapper,
                                        WorkflowRunMapper runMapper,
                                        WorkflowStepRunMapper stepMapper,
                                        FeaturePointsService featurePointsService,
                                        PointsService pointsService,
                                        GenTaskService genTaskService,
                                        ImageDispatchService imageDispatchService,
                                        LlmDispatchService llmDispatchService,
                                        VideoAgentService videoAgentService,
                                        MimoClient mimoClient,
                                        WorkflowModelResolver modelResolver,
                                        WorkflowTemplateRegistry registry,
                                        WorkflowEventService eventService,
                                        SysLlmModelMapper modelMapper,
                                        @Qualifier("workflowRunExecutor") Executor executor) {
        this.artifactService = artifactService;
        this.artifactMapper = artifactMapper;
        this.runMapper = runMapper;
        this.stepMapper = stepMapper;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
        this.imageDispatchService = imageDispatchService;
        this.llmDispatchService = llmDispatchService;
        this.videoAgentService = videoAgentService;
        this.mimoClient = mimoClient;
        this.modelResolver = modelResolver;
        this.registry = registry;
        this.eventService = eventService;
        this.modelMapper = modelMapper;
        this.executor = executor;
    }

    /**
     * 是否支持按产物粒度重生成；缺少生成参数时返回 false，调用方回退整步重跑。
     */
    public boolean supports(WorkflowArtifact artifact) {
        Map<String, Object> meta = meta(artifact);
        if (artifact == null || artifact.getArtifactType() == null) {
            return false;
        }
        return switch (artifact.getArtifactType()) {
            case "image" -> StringUtils.hasText(string(meta.get("prompt")));
            case "video" -> StringUtils.hasText(string(meta.get("prompt")));
            case "audio" -> StringUtils.hasText(string(meta.get("text")));
            case "text" -> StringUtils.hasText(string(meta.get("systemPrompt")))
                    || StringUtils.hasText(string(meta.get("userPrompt")));
            default -> false;
        };
    }

    public void submit(WorkflowRun run, WorkflowArtifact artifact) {
        WorkflowArtifact update = new WorkflowArtifact();
        update.setId(artifact.getId());
        update.setStatus("regenerating");
        artifactMapper.updateById(update);
        executor.execute(() -> execute(run, artifact));
    }

    private void execute(WorkflowRun run, WorkflowArtifact artifact) {
        int cost = 0;
        Long taskId = null;
        String featureCode = featureCode(run, artifact);
        try {
            WorkflowStepRun step = artifact.getStepId() == null ? null : stepMapper.selectById(artifact.getStepId());
            String stepName = step == null ? artifact.getTitle() : step.getName();
            taskId = genTaskService.createSubTask(run.getUserId(), "workflow_agent",
                    "workflow_" + (step == null ? "artifact" : step.getStepType().toLowerCase()),
                    platform(run.getWorkflowCode()), run.getParentTaskId(),
                    "重新生成：" + stepName, null);
            int rawCost = featureCode == null ? 0 : Math.max(0, featurePointsService.getCost(featureCode));
            if (rawCost > 0) {
                cost = pointsService.deductWithActual(run.getUserId(), rawCost, taskId,
                        featureCode, "工作流产物重生成: " + artifact.getTitle(), "workflow_agent");
            }
            Map<String, Object> meta = meta(artifact);
            WorkflowArtifactDraft draft = generate(artifact, meta);
            WorkflowArtifact saved = artifactService.newVersion(artifact,
                    draft.getContent(), draft.getUrl(), draft.getCoverUrl(), draft.getMimeType(), meta);
            WorkflowArtifact previous = new WorkflowArtifact();
            previous.setId(artifact.getId());
            previous.setStatus("superseded");
            artifactMapper.updateById(previous);
            eventService.publish(run.getId(), "artifact", artifactService.toVO(saved));
            if (taskId != null) {
                genTaskService.markSuccess(taskId, resultOf(saved));
            }
            if (run.getId() != null) {
                UpdateWrapper<WorkflowRun> wrapper = new UpdateWrapper<>();
                wrapper.eq("id", run.getId()).setSql("actual_points = actual_points + " + cost);
                runMapper.update(null, wrapper);
            }
        } catch (Exception e) {
            log.warn("[工作流] 产物重生成失败 artifactId={}: {}", artifact.getId(), e.getMessage());
            WorkflowArtifact reset = new WorkflowArtifact();
            reset.setId(artifact.getId());
            reset.setStatus("ready");
            artifactMapper.updateById(reset);
            if (cost > 0) {
                pointsService.recharge(run.getUserId(), cost, "工作流产物重生成失败退款", null, "workflow_agent");
            }
            if (taskId != null) {
                genTaskService.markFailed(taskId, e.getMessage());
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("artifactId", artifact.getId());
            payload.put("code", "ARTIFACT_REGENERATE_FAILED");
            payload.put("message", e.getMessage());
            payload.put("retryable", true);
            eventService.publish(run.getId(), "error", payload);
        }
    }

    private WorkflowArtifactDraft generate(WorkflowArtifact artifact, Map<String, Object> meta) {
        return switch (artifact.getArtifactType()) {
            case "image" -> image(artifact, meta);
            case "video" -> video(artifact, meta);
            case "audio" -> audio(artifact, meta);
            case "text" -> text(artifact, meta);
            default -> throw new WorkflowStepException("UNSUPPORTED_ARTIFACT", "该产物类型不支持重生成", false);
        };
    }

    private WorkflowArtifactDraft image(WorkflowArtifact artifact, Map<String, Object> meta) {
        String modelCode = string(meta.get("modelCode"));
        if (!StringUtils.hasText(modelCode)) {
            modelCode = modelResolver.imageModelCode();
        }
        String response = imageDispatchService.generateImage(modelCode, string(meta.get("prompt")),
                defaultString(meta.get("aspectRatio"), "1:1"), string(meta.get("referenceImage")));
        List<String> urls = XiaohongshuImageFlow.extractImageUrls(response);
        String url = urls == null || urls.isEmpty() ? response : urls.get(0);
        if (!StringUtils.hasText(url)) {
            throw new WorkflowStepException("IMAGE_FAILED", "图片生成未返回地址", true);
        }
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.image(artifact.getTitle(), url);
        draft.setMeta(meta);
        return draft;
    }

    private WorkflowArtifactDraft video(WorkflowArtifact artifact, Map<String, Object> meta) {
        SysLlmModel model = null;
        Object modelId = meta.get("modelId");
        if (modelId != null) {
            try {
                model = modelMapper.selectById(Long.valueOf(String.valueOf(modelId)));
            } catch (Exception ignored) {
                model = null;
            }
        }
        if (model == null) {
            model = modelResolver.videoModel();
        }
        String shotId = defaultString(meta.get("shotId"), "shot_1");
        String thirdPartyTaskId = videoAgentService.generateShotVideo(model.getId(), shotId,
                string(meta.get("prompt")), intValue(meta.get("duration"), 5),
                defaultString(meta.get("aspectRatio"), "9:16"), null, null, null,
                false, string(meta.get("firstFrame")));
        Map<String, Object> status = waitVideo(model, thirdPartyTaskId);
        String url = string(status.get("videoUrl"));
        if (!StringUtils.hasText(url)) {
            throw new WorkflowStepException("VIDEO_EMPTY", "视频生成未返回地址", true);
        }
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.video(artifact.getTitle(), url,
                string(status.get("coverUrl")));
        draft.setMeta(meta);
        return draft;
    }

    private WorkflowArtifactDraft audio(WorkflowArtifact artifact, Map<String, Object> meta) {
        String audioUrl = mimoClient.synthesizeSpeech(string(meta.get("text")),
                modelResolver.voiceId(string(meta.get("voiceId"))),
                MimoClient.MODEL_TTS_PRESET, null, null, Map.of());
        if (!StringUtils.hasText(audioUrl)) {
            throw new WorkflowStepException("TTS_FAILED", "语音合成未返回音频地址", true);
        }
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.audio(artifact.getTitle(), audioUrl);
        draft.setMeta(meta);
        return draft;
    }

    private WorkflowArtifactDraft text(WorkflowArtifact artifact, Map<String, Object> meta) {
        String response = llmDispatchService.chat(modelResolver.textModelCode(),
                string(meta.get("systemPrompt")), string(meta.get("userPrompt")));
        if (!StringUtils.hasText(response)) {
            throw new WorkflowStepException("EMPTY_RESPONSE", "大模型未返回内容", true);
        }
        String content = clean(response);
        String jsonField = string(meta.get("jsonField"));
        if (StringUtils.hasText(jsonField)) {
            content = formatValue(parseJson(content).get(jsonField));
        }
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.text(artifact.getTitle(), content);
        draft.setMeta(meta);
        return draft;
    }

    private Map<String, Object> waitVideo(SysLlmModel model, String taskId) {
        long deadline = System.currentTimeMillis() + VIDEO_TIMEOUT_MS;
        String provider = model.getProvider();
        String apiModel = StringUtils.hasText(model.getModelName()) ? model.getModelName() : model.getCode();
        while (System.currentTimeMillis() < deadline) {
            Map<String, Object> status = videoAgentService.queryVideoStatus(provider, taskId, apiModel);
            String state = String.valueOf(status.get("status"));
            if ("success".equals(state)) {
                return status;
            }
            if ("failed".equals(state)) {
                throw new WorkflowStepException("VIDEO_FAILED", "视频生成失败", true);
            }
            sleep(POLL_INTERVAL_MS);
        }
        throw new WorkflowStepException("VIDEO_TIMEOUT", "视频生成超时", true);
    }

    private String featureCode(WorkflowRun run, WorkflowArtifact artifact) {
        if (artifact.getStepId() == null) {
            return null;
        }
        WorkflowStepRun step = stepMapper.selectById(artifact.getStepId());
        if (step == null) {
            return null;
        }
        WorkflowDefinition definition = definition(run);
        if (definition != null) {
            for (WorkflowDefinition.StepDef stepDef : definition.getSteps()) {
                if (stepDef.getKey().equals(step.getStepKey())) {
                    return stepDef.getFeatureCode();
                }
            }
        }
        return switch (step.getStepType()) {
            case "TEXT_GENERATE" -> "marketing:generate";
            case "IMAGE_GENERATE" -> "image:generate";
            case "VIDEO_GENERATE" -> "video:agent";
            case "TTS" -> "voice_tts";
            default -> null;
        };
    }

    private WorkflowDefinition definition(WorkflowRun run) {
        if (StringUtils.hasText(run.getDefinitionJson())) {
            try {
                return JSONUtil.toBean(run.getDefinitionJson(), WorkflowDefinition.class);
            } catch (Exception ignored) {
                /* 使用注册表兜底 */
            }
        }
        return registry.get(run.getWorkflowCode());
    }

    private GenerateResult resultOf(WorkflowArtifact artifact) {
        GenerateResult result = new GenerateResult();
        if ("text".equals(artifact.getArtifactType())) {
            result.setContent(artifact.getContent());
        } else if ("image".equals(artifact.getArtifactType())) {
            result.setImageUrls(List.of(artifact.getUrl()));
        } else if ("video".equals(artifact.getArtifactType())) {
            result.setVideoUrl(artifact.getUrl());
            result.setCoverUrl(artifact.getCoverUrl());
        } else if ("audio".equals(artifact.getArtifactType())) {
            result.setAudioUrl(artifact.getUrl());
        }
        return result;
    }

    private JSONObject parseJson(String text) {
        String body = text.trim();
        if (body.startsWith("```")) {
            body = body.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        int start = body.indexOf('{');
        int end = body.lastIndexOf('}');
        if (start >= 0 && end > start) {
            body = body.substring(start, end + 1);
        }
        try {
            return JSONUtil.parseObj(body);
        } catch (Exception e) {
            throw new WorkflowStepException("JSON_INVALID", "大模型返回格式不是有效 JSON", true);
        }
    }

    private String formatValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof List<?> list) {
            StringBuilder sb = new StringBuilder();
            for (Object item : list) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append("- ").append(item);
            }
            return sb.toString();
        }
        return String.valueOf(value);
    }

    private String clean(String text) {
        return text.replaceAll("(?s)```json\\s*", "").replaceAll("(?s)```\\s*$", "").trim();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> meta(WorkflowArtifact artifact) {
        if (artifact == null || !StringUtils.hasText(artifact.getMetaJson())) {
            return new LinkedHashMap<>();
        }
        try {
            return JSONUtil.toBean(artifact.getMetaJson(), Map.class);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private String platform(String code) {
        return switch (code) {
            case "xhs_note_pack" -> "小红书";
            case "douyin_product_video" -> "抖音";
            case "wechat_article_pack" -> "微信公众号";
            default -> "一站式工作流";
        };
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String defaultString(Object value, String fallback) {
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }

    private int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception e) {
            return fallback;
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WorkflowStepException("INTERRUPTED", "任务被中断", false);
        }
    }
}
