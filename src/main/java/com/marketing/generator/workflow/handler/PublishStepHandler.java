package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.dto.publish.CreatePublishDTO;
import com.marketing.generator.entity.WorkflowArtifact;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.mapper.WorkflowArtifactMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.service.PublishService;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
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
 * 发布草稿步骤：把已生成的文案与媒体写入发布中心。
 */
@Component
public class PublishStepHandler implements WorkflowStepHandler {

    private final PublishService publishService;
    private final WorkflowArtifactMapper artifactMapper;
    private final WorkflowRunMapper runMapper;

    public PublishStepHandler(PublishService publishService, WorkflowArtifactMapper artifactMapper,
                              WorkflowRunMapper runMapper) {
        this.publishService = publishService;
        this.artifactMapper = artifactMapper;
        this.runMapper = runMapper;
    }

    @Override
    public String type() {
        return "PUBLISH";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        Map<String, Object> params = context.params();
        String title = firstNonBlank(
                context.render("${steps.copy.title}"),
                context.render("${steps.copy.titles}"),
                context.render("${steps.script.title}"),
                context.inputString("productName"),
                context.inputString("topic"));
        String body = firstNonBlank(
                context.render("${steps.copy.body}"),
                context.render("${steps.copy.text}"),
                context.render("${steps.article.text}"),
                context.render("${steps.script.script}"),
                "由一站式工作流生成，请补充发布正文。");
        String platform = normalizePlatform(String.valueOf(params.getOrDefault("platform", "")));
        List<String> platforms = new ArrayList<>();
        if (StringUtils.hasText(platform)) {
            platforms.add(platform);
        }
        Object inputPlatforms = context.getInput().get("platforms");
        if (inputPlatforms instanceof List<?> list) {
            for (Object item : list) {
                String code = normalizePlatform(String.valueOf(item));
                if (StringUtils.hasText(code) && !platforms.contains(code)) {
                    platforms.add(code);
                }
            }
        }
        if (platforms.isEmpty()) {
            throw new WorkflowStepException("PLATFORM_EMPTY", "未指定发布平台", false);
        }

        List<String> mediaUrls = new ArrayList<>();
        List<WorkflowArtifact> artifacts = artifactMapper.selectList(new LambdaQueryWrapper<WorkflowArtifact>()
                .eq(WorkflowArtifact::getRunId, context.getRun().getId())
                .in(WorkflowArtifact::getArtifactType, List.of("image", "video"))
                .isNotNull(WorkflowArtifact::getUrl)
                .orderByAsc(WorkflowArtifact::getId)
                .last("LIMIT 30"));
        for (WorkflowArtifact artifact : artifacts) {
            if (StringUtils.hasText(artifact.getUrl())) {
                mediaUrls.add(artifact.getUrl());
            }
        }
        Long coverId = context.getRun().getCoverArtifactId();
        if (coverId != null) {
            for (WorkflowArtifact artifact : artifacts) {
                if (coverId.equals(artifact.getId()) && StringUtils.hasText(artifact.getUrl())) {
                    mediaUrls.remove(artifact.getUrl());
                    mediaUrls.add(0, artifact.getUrl());
                    break;
                }
            }
        }

        context.report("正在创建发布草稿");
        CreatePublishDTO dto = new CreatePublishDTO();
        dto.setTitle(title);
        dto.setBody(body);
        dto.setPlatforms(platforms);
        dto.setMediaUrls(mediaUrls);
        dto.setGenTaskId(context.getTaskId());
        Long flowId = publishService.createPublish(dto, context.getUserId(), context.getTaskId());
        if (flowId == null) {
            throw new WorkflowStepException("PUBLISH_FAILED", "发布流创建失败", true);
        }
        WorkflowRun runUpdate = new WorkflowRun();
        runUpdate.setId(context.getRun().getId());
        runUpdate.setPublishFlowId(flowId);
        runMapper.updateById(runUpdate);

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("publishFlowId", flowId);
        meta.put("platforms", platforms);
        meta.put("mediaCount", mediaUrls.size());
        String content = "## 发布草稿已创建\n\n- 平台：" + String.join("、", platforms)
                + "\n- 媒体：" + mediaUrls.size() + " 个\n- 发布流ID：" + flowId;
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.draft("发布草稿", content, meta);

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("draft", content);
        outputs.put("publishFlowId", flowId);
        outputs.put("platforms", platforms);
        WorkflowStepResult result = WorkflowStepResult.of(outputs, List.of(draft));
        result.setMessage("发布草稿创建完成");
        return result;
    }

    private String normalizePlatform(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String v = value.trim().toLowerCase();
        return switch (v) {
            case "小红书", "xiaohongshu", "redbook" -> "xiaohongshu";
            case "抖音", "douyin", "tiktok" -> "douyin";
            case "公众号", "wechat", "weixin" -> "wechat";
            case "微博", "weibo" -> "weibo";
            case "b站", "bilibili" -> "bilibili";
            default -> v;
        };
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
