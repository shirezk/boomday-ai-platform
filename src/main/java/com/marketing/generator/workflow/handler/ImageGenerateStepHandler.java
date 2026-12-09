package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
import com.marketing.generator.workflow.WorkflowModelResolver;
import com.marketing.generator.workflow.WorkflowStepContext;
import com.marketing.generator.workflow.WorkflowStepException;
import com.marketing.generator.workflow.WorkflowStepHandler;
import com.marketing.generator.workflow.WorkflowStepResult;
import com.marketing.generator.workflow.WorkflowTemplateRenderer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 图片生成步骤：支持普通批量配图与按分镜逐镜首帧。
 */
@Component
public class ImageGenerateStepHandler implements WorkflowStepHandler {

    private final ImageDispatchService imageDispatchService;
    private final WorkflowModelResolver modelResolver;

    public ImageGenerateStepHandler(ImageDispatchService imageDispatchService,
                                    WorkflowModelResolver modelResolver) {
        this.imageDispatchService = imageDispatchService;
        this.modelResolver = modelResolver;
    }

    @Override
    public String type() {
        return "IMAGE_GENERATE";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        Map<String, Object> params = context.params();
        String modelCode = modelResolver.imageModelCode();
        String aspectRatio = string(params.get("aspectRatio"), "1:1");
        String reference = firstReference(params);
        boolean perShot = WorkflowTemplateRenderer.boolValue(params.get("perShot"), false);

        Map<String, Object> outputs = new LinkedHashMap<>();
        List<WorkflowArtifactDraft> artifacts = new ArrayList<>();
        List<String> urls = new ArrayList<>();

        if (perShot) {
            List<Map<String, Object>> shots = shots(context);
            if (shots.isEmpty()) {
                throw new WorkflowStepException("SHOTS_EMPTY", "分镜脚本为空，无法生成首帧", false);
            }
            Map<String, String> frames = new LinkedHashMap<>();
            int index = 1;
            for (Map<String, Object> shot : shots) {
                checkCancelled(context);
                String shotId = string(shot.get("shotId"), "shot_" + index);
                String prompt = string(shot.get("imagePrompt"), "");
                if (!StringUtils.hasText(prompt)) {
                    prompt = string(shot.get("action"), context.inputString("productName"));
                }
                context.report("正在生成首帧图 " + index + "/" + shots.size());
                String url = generate(modelCode, prompt, aspectRatio, reference);
                urls.add(url);
                frames.put(shotId, url);
                WorkflowArtifactDraft draft = WorkflowArtifactDraft.image("首帧图 " + index, url);
                draft.getMeta().put("shotId", shotId);
                draft.getMeta().put("prompt", prompt);
                draft.getMeta().put("aspectRatio", aspectRatio);
                draft.getMeta().put("modelCode", modelCode);
                if (StringUtils.hasText(reference)) {
                    draft.getMeta().put("referenceImage", reference);
                }
                artifacts.add(draft);
                index++;
            }
            outputs.put("frames", frames);
        } else {
            int count = resolveCount(params);
            String promptTemplate = string(params.get("promptTemplate"), context.getStepDef().getName());
            String title = string(params.get("title"), context.getStepDef().getName());
            for (int i = 1; i <= count; i++) {
                checkCancelled(context);
                context.report("正在生成" + title + " " + i + "/" + count);
                String prompt = WorkflowTemplateRenderer.render(promptTemplate, context.getInput(),
                        context.getStepOutputs(), i);
                String url = generate(modelCode, prompt, aspectRatio, reference);
                urls.add(url);
                WorkflowArtifactDraft draft = WorkflowArtifactDraft.image(title + " " + i, url);
                draft.getMeta().put("index", i);
                draft.getMeta().put("prompt", prompt);
                draft.getMeta().put("aspectRatio", aspectRatio);
                draft.getMeta().put("modelCode", modelCode);
                if (StringUtils.hasText(reference)) {
                    draft.getMeta().put("referenceImage", reference);
                }
                artifacts.add(draft);
            }
        }

        outputs.put("urls", urls);
        outputs.put("url", urls.isEmpty() ? "" : urls.get(0));
        WorkflowStepResult result = WorkflowStepResult.of(outputs, artifacts);
        result.setMessage("图片生成完成");
        return result;
    }

    private String generate(String modelCode, String prompt, String aspectRatio, String reference) {
        if (!StringUtils.hasText(prompt)) {
            throw new WorkflowStepException("PROMPT_EMPTY", "图片提示词为空", false);
        }
        String response = imageDispatchService.generateImage(modelCode, prompt, aspectRatio, reference);
        List<String> urls = XiaohongshuImageFlow.extractImageUrls(response);
        if (urls == null || urls.isEmpty()) {
            if (response != null && response.startsWith("http")) {
                return response;
            }
            String snippet = response == null ? "null" : response.substring(0, Math.min(200, response.length()));
            throw new WorkflowStepException("IMAGE_FAILED", "图片生成未返回地址: " + snippet, true);
        }
        return urls.get(0);
    }

    private int resolveCount(Map<String, Object> params) {
        Object raw = params.get("count");
        int count = WorkflowTemplateRenderer.intValue(raw, 1);
        if (count < 1) {
            count = 1;
        }
        return Math.min(count, 10);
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
        if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                List<Map<String, Object>> result = new ArrayList<>();
                for (Map<?, ?> item : JSONUtil.toList(text, Map.class)) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : item.entrySet()) {
                        copy.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                    result.add(copy);
                }
                return result;
            } catch (Exception ignored) {
                return List.of();
            }
        }
        return List.of();
    }

    private String firstReference(Map<String, Object> params) {
        Object value = params.get("referenceImages");
        if (value instanceof List<?> list && !list.isEmpty()) {
            return String.valueOf(list.get(0));
        }
        Object single = params.get("referenceImage");
        return single == null ? null : String.valueOf(single);
    }

    private void checkCancelled(WorkflowStepContext context) {
        if (context.isCancelled()) {
            throw new WorkflowStepException("CANCELLED", "用户已取消", false);
        }
    }

    private String string(Object value, String fallback) {
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }
}
