package com.marketing.generator.workflow.handler;

import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.service.VideoAgentService;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
import com.marketing.generator.workflow.WorkflowModelResolver;
import com.marketing.generator.workflow.WorkflowStepContext;
import com.marketing.generator.workflow.WorkflowStepException;
import com.marketing.generator.workflow.WorkflowStepHandler;
import com.marketing.generator.workflow.WorkflowStepResult;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分镜视频生成步骤：逐镜提交第三方视频任务并轮询结果。
 */
@Component
public class VideoGenerateStepHandler implements WorkflowStepHandler {

    private static final long POLL_INTERVAL_MS = 5_000L;
    private static final long SHOT_TIMEOUT_MS = 10 * 60 * 1000L;

    private final VideoAgentService videoAgentService;
    private final WorkflowModelResolver modelResolver;

    public VideoGenerateStepHandler(VideoAgentService videoAgentService,
                                    WorkflowModelResolver modelResolver) {
        this.videoAgentService = videoAgentService;
        this.modelResolver = modelResolver;
    }

    @Override
    public String type() {
        return "VIDEO_GENERATE";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        SysLlmModel videoModel = modelResolver.videoModel();
        List<Map<String, Object>> shots = shots(context);
        if (shots.isEmpty()) {
            throw new WorkflowStepException("SHOTS_EMPTY", "分镜脚本为空，无法生成视频", false);
        }
        String aspectRatio = context.inputString("aspectRatio");
        if (!StringUtils.hasText(aspectRatio)) {
            aspectRatio = videoModel.getVideoAspectRatio() == null ? "9:16" : videoModel.getVideoAspectRatio();
        }
        boolean withAudio = context.inputBool("withAudio", false);
        Map<String, Object> frames = frames(context);
        List<Map<String, Object>> videos = new ArrayList<>();
        List<WorkflowArtifactDraft> artifacts = new ArrayList<>();

        int index = 1;
        for (Map<String, Object> shot : shots) {
            checkCancelled(context);
            String shotId = string(shot.get("shotId"), "shot_" + index);
            String prompt = firstNonBlank(string(shot.get("imagePrompt"), ""), string(shot.get("action"), ""));
            int duration = intValue(shot.get("duration"), 5);
            String firstFrame = frames.get(shotId) == null ? null : String.valueOf(frames.get(shotId));
            context.report("正在生成分镜视频 " + index + "/" + shots.size());
            String thirdPartyTaskId = videoAgentService.generateShotVideo(
                    videoModel.getId(), shotId, prompt, duration, aspectRatio,
                    null, null, null, withAudio, firstFrame);
            Map<String, Object> status = waitForVideo(videoModel, thirdPartyTaskId, context);
            String videoUrl = string(status.get("videoUrl"), "");
            if (!StringUtils.hasText(videoUrl)) {
                throw new WorkflowStepException("VIDEO_EMPTY", "分镜 " + shotId + " 未返回视频地址", true);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("shotId", shotId);
            item.put("videoUrl", videoUrl);
            item.put("coverUrl", status.get("coverUrl"));
            item.put("duration", duration);
            videos.add(item);
            WorkflowArtifactDraft draft = WorkflowArtifactDraft.video(
                    "分镜视频 " + index, videoUrl, string(status.get("coverUrl"), null));
            draft.getMeta().put("shotId", shotId);
            draft.getMeta().put("prompt", prompt);
            draft.getMeta().put("duration", duration);
            draft.getMeta().put("aspectRatio", aspectRatio);
            draft.getMeta().put("modelId", videoModel.getId());
            if (StringUtils.hasText(firstFrame)) {
                draft.getMeta().put("firstFrame", firstFrame);
            }
            artifacts.add(draft);
            index++;
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("videos", videos);
        outputs.put("videoUrl", videos.isEmpty() ? "" : videos.get(0).get("videoUrl"));
        WorkflowStepResult result = WorkflowStepResult.of(outputs, artifacts);
        result.setMessage("分镜视频生成完成");
        return result;
    }

    private Map<String, Object> waitForVideo(SysLlmModel videoModel, String taskId,
                                             WorkflowStepContext context) {
        long deadline = System.currentTimeMillis() + SHOT_TIMEOUT_MS;
        String provider = videoModel.getProvider();
        String apiModel = StringUtils.hasText(videoModel.getModelName())
                ? videoModel.getModelName() : videoModel.getCode();
        while (System.currentTimeMillis() < deadline) {
            checkCancelled(context);
            Map<String, Object> status = videoAgentService.queryVideoStatus(provider, taskId, apiModel);
            String state = String.valueOf(status.get("status"));
            if ("success".equals(state)) {
                return status;
            }
            if ("failed".equals(state)) {
                throw new WorkflowStepException("VIDEO_FAILED",
                        string(status.get("message"), "视频生成失败"), true);
            }
            context.report("视频生成中，请稍候");
            sleep(POLL_INTERVAL_MS);
        }
        throw new WorkflowStepException("VIDEO_TIMEOUT", "视频生成超时", true);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> shots(WorkflowStepContext context) {
        Object value = context.outputs("script").get("shots");
        if (value instanceof List<?> list) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        copy.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                    result.add(copy);
                }
            }
            return result;
        }
        return List.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> frames(WorkflowStepContext context) {
        Object value = context.outputs("frames").get("frames");
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        return Map.of();
    }

    private void checkCancelled(WorkflowStepContext context) {
        if (context.isCancelled()) {
            throw new WorkflowStepException("CANCELLED", "用户已取消", false);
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

    private String firstNonBlank(String first, String second) {
        return StringUtils.hasText(first) ? first : second;
    }

    private String string(Object value, String fallback) {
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
}
