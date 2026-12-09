package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.service.LlmDispatchService;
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
 * 文本生成步骤：调用 LLM，支持普通文本与 JSON 字段两种输出。
 */
@Component
public class TextGenerateStepHandler implements WorkflowStepHandler {

    private final LlmDispatchService llmDispatchService;
    private final WorkflowModelResolver modelResolver;

    public TextGenerateStepHandler(LlmDispatchService llmDispatchService,
                                   WorkflowModelResolver modelResolver) {
        this.llmDispatchService = llmDispatchService;
        this.modelResolver = modelResolver;
    }

    @Override
    public String type() {
        return "TEXT_GENERATE";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        Map<String, Object> params = context.params();
        String systemPrompt = context.render(string(params.get("systemPrompt")));
        String userPrompt = context.render(string(params.get("promptTemplate")));
        if (!StringUtils.hasText(userPrompt)) {
            throw new WorkflowStepException("PROMPT_EMPTY", "文本提示词为空", false);
        }
        context.report("正在调用大模型生成内容");
        String response = llmDispatchService.chat(modelResolver.textModelCode(), systemPrompt, userPrompt);
        if (!StringUtils.hasText(response)) {
            throw new WorkflowStepException("EMPTY_RESPONSE", "大模型未返回内容", true);
        }
        String cleaned = clean(response);

        List<String> jsonFields = stringList(params.get("jsonFields"));
        Map<String, Object> outputs = new LinkedHashMap<>();
        List<WorkflowArtifactDraft> artifacts = new ArrayList<>();
        outputs.put("text", cleaned);

        if (!jsonFields.isEmpty()) {
            JSONObject json = parseJson(cleaned);
            Map<String, String> labels = stringMap(params.get("jsonLabels"));
            for (String field : jsonFields) {
                Object value = json.get(field);
                outputs.put(field, value);
                String label = labels.getOrDefault(field, field);
                WorkflowArtifactDraft draft = WorkflowArtifactDraft.text(label, formatValue(value));
                fillMeta(draft, systemPrompt, userPrompt, field, field);
                artifacts.add(draft);
            }
        } else {
            String outputKey = context.getStepDef().getOutputs().isEmpty()
                    ? "text" : context.getStepDef().getOutputs().get(0).getKey();
            outputs.put(outputKey, cleaned);
            WorkflowArtifactDraft draft = WorkflowArtifactDraft.text(context.getStepDef().getName(), cleaned);
            fillMeta(draft, systemPrompt, userPrompt, outputKey, null);
            artifacts.add(draft);
        }
        WorkflowStepResult result = WorkflowStepResult.of(outputs, artifacts);
        result.setMessage("文本生成完成");
        return result;
    }

    private void fillMeta(WorkflowArtifactDraft draft, String systemPrompt, String userPrompt,
                          String outputKey, String jsonField) {
        draft.getMeta().put("systemPrompt", systemPrompt);
        draft.getMeta().put("userPrompt", userPrompt);
        draft.getMeta().put("outputKey", outputKey);
        if (StringUtils.hasText(jsonField)) {
            draft.getMeta().put("jsonField", jsonField);
        }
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

    private String clean(String text) {
        return text.replaceAll("(?s)```json\\s*", "").replaceAll("(?s)```\\s*$", "").trim();
    }

    private String formatValue(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof JSONArray array) {
            StringBuilder sb = new StringBuilder();
            for (Object item : array) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append("- ").append(item);
            }
            return sb.toString();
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

    private List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                result.add(String.valueOf(item));
            }
            return result;
        }
        return List.of();
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> stringMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, String> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
            return result;
        }
        return Map.of();
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
