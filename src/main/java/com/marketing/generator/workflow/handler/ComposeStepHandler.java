package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.entity.VideoProject;
import com.marketing.generator.entity.VideoRenderJob;
import com.marketing.generator.entity.VideoShot;
import com.marketing.generator.mapper.VideoProjectMapper;
import com.marketing.generator.mapper.VideoRenderJobMapper;
import com.marketing.generator.mapper.VideoShotMapper;
import com.marketing.generator.service.VideoComposeService;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
import com.marketing.generator.workflow.WorkflowStepContext;
import com.marketing.generator.workflow.WorkflowStepException;
import com.marketing.generator.workflow.WorkflowStepHandler;
import com.marketing.generator.workflow.WorkflowStepResult;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 视频合成步骤：把分镜视频片段交给 ffmpeg 合成成片。
 */
@Component
public class ComposeStepHandler implements WorkflowStepHandler {

    private static final long POLL_INTERVAL_MS = 3_000L;
    private static final long COMPOSE_TIMEOUT_MS = 20 * 60 * 1000L;

    private final VideoComposeService videoComposeService;
    private final VideoProjectMapper projectMapper;
    private final VideoShotMapper shotMapper;
    private final VideoRenderJobMapper renderJobMapper;

    public ComposeStepHandler(VideoComposeService videoComposeService,
                              VideoProjectMapper projectMapper,
                              VideoShotMapper shotMapper,
                              VideoRenderJobMapper renderJobMapper) {
        this.videoComposeService = videoComposeService;
        this.projectMapper = projectMapper;
        this.shotMapper = shotMapper;
        this.renderJobMapper = renderJobMapper;
    }

    @Override
    public String type() {
        return "COMPOSE";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        if (!videoComposeService.isFfmpegAvailable()) {
            throw new WorkflowStepException("FFMPEG_MISSING",
                    "服务器未安装 ffmpeg，无法合成成片，请关闭自动合成或联系管理员", false);
        }
        List<Map<String, Object>> videos = videos(context);
        if (videos.isEmpty()) {
            throw new WorkflowStepException("VIDEO_EMPTY", "没有可合成的视频片段", false);
        }
        Map<String, Map<String, Object>> shotMap = shotMap(context);

        int totalDuration = 0;
        for (Map<String, Object> video : videos) {
            totalDuration += intValue(video.get("duration"), 5);
        }

        VideoProject project = new VideoProject();
        project.setUserId(context.getUserId());
        project.setTitle(firstNonBlank(context.inputString("productName"), "工作流短视频"));
        project.setTopic(firstNonBlank(context.inputString("productName"), context.inputString("topic")));
        project.setStatus("COMPOSING");
        project.setProgress(90);
        project.setAspectRatio(firstNonBlank(context.inputString("aspectRatio"), "9:16"));
        project.setTotalDuration(totalDuration);
        project.setConfigJson("{}");
        project.setEstimatedPoints(0);
        project.setConsumedPoints(0);
        project.setCreateTime(LocalDateTime.now());
        project.setUpdateTime(LocalDateTime.now());
        projectMapper.insert(project);

        int index = 1;
        for (Map<String, Object> video : videos) {
            String shotId = String.valueOf(video.get("shotId"));
            Map<String, Object> scriptShot = shotMap.getOrDefault(shotId, Map.of());
            VideoShot shot = new VideoShot();
            shot.setProjectId(project.getId());
            shot.setUserId(context.getUserId());
            shot.setShotKey(shotId);
            shot.setShotNo(index);
            shot.setDuration(intValue(video.get("duration"), 5));
            shot.setVideoUrl(String.valueOf(video.get("videoUrl")));
            shot.setStatus("VIDEO_READY");
            shot.setNarration(String.valueOf(scriptShot.getOrDefault("narration", "")));
            shot.setSubtitle(String.valueOf(scriptShot.getOrDefault("subtitle", "")));
            shot.setPointsCost(0);
            shot.setCreateTime(LocalDateTime.now());
            shot.setUpdateTime(LocalDateTime.now());
            shotMapper.insert(shot);
            index++;
        }

        VideoRenderJob job = new VideoRenderJob();
        job.setProjectId(project.getId());
        job.setUserId(context.getUserId());
        job.setStatus("PENDING");
        job.setStage("PENDING");
        job.setProgress(0);
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("subtitles", context.params().getOrDefault("subtitles", true));
        config.put("transition", context.params().getOrDefault("transition", "fade"));
        config.put("cover", context.params().getOrDefault("cover", true));
        job.setConfigJson(JSONUtil.toJsonStr(config));
        job.setCreateTime(LocalDateTime.now());
        job.setUpdateTime(LocalDateTime.now());
        renderJobMapper.insert(job);

        context.report("正在合成成片");
        videoComposeService.composeAsync(job.getId());

        long deadline = System.currentTimeMillis() + COMPOSE_TIMEOUT_MS;
        VideoRenderJob latest = null;
        while (System.currentTimeMillis() < deadline) {
            if (context.isCancelled()) {
                throw new WorkflowStepException("CANCELLED", "用户已取消", false);
            }
            latest = renderJobMapper.selectById(job.getId());
            if (latest != null) {
                if ("SUCCESS".equalsIgnoreCase(latest.getStatus())) {
                    break;
                }
                if ("FAILED".equalsIgnoreCase(latest.getStatus())) {
                    throw new WorkflowStepException("COMPOSE_FAILED",
                            firstNonBlank(latest.getErrorMsg(), "视频合成失败"), true);
                }
                context.report("视频合成中：" + latest.getProgress() + "%");
            }
            sleep(POLL_INTERVAL_MS);
        }
        if (latest == null || !"SUCCESS".equalsIgnoreCase(latest.getStatus())
                || !StringUtils.hasText(latest.getOutputUrl())) {
            throw new WorkflowStepException("COMPOSE_TIMEOUT", "视频合成超时", true);
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("videoUrl", latest.getOutputUrl());
        outputs.put("coverUrl", latest.getCoverUrl());
        WorkflowStepResult result = WorkflowStepResult.of(outputs,
                List.of(WorkflowArtifactDraft.video("合成成片", latest.getOutputUrl(), latest.getCoverUrl())));
        result.setMessage("视频合成完成");
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> videos(WorkflowStepContext context) {
        Object value = context.outputs("shots").get("videos");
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
        List<Map<String, Object>> result = new ArrayList<>();
        Object single = context.outputs("shots").get("videoUrl");
        if (single != null && StringUtils.hasText(String.valueOf(single))) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("shotId", "shot_001");
            item.put("videoUrl", single);
            item.put("duration", context.inputInt("duration", 5));
            result.add(item);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Object>> shotMap(WorkflowStepContext context) {
        Object value = context.outputs("script").get("shots");
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        copy.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                    result.put(String.valueOf(copy.get("shotId")), copy);
                }
            }
        }
        return result;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WorkflowStepException("INTERRUPTED", "任务被中断", false);
        }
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

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return "";
    }
}
