package com.marketing.generator.workflow.handler;

import com.marketing.generator.integration.MimoClient;
import com.marketing.generator.workflow.WorkflowArtifactDraft;
import com.marketing.generator.workflow.WorkflowModelResolver;
import com.marketing.generator.workflow.WorkflowStepContext;
import com.marketing.generator.workflow.WorkflowStepException;
import com.marketing.generator.workflow.WorkflowStepHandler;
import com.marketing.generator.workflow.WorkflowStepResult;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 语音合成步骤：复用 MiMo 预置音色 TTS。
 */
@Component
public class TtsStepHandler implements WorkflowStepHandler {

    private final MimoClient mimoClient;
    private final WorkflowModelResolver modelResolver;

    public TtsStepHandler(MimoClient mimoClient, WorkflowModelResolver modelResolver) {
        this.mimoClient = mimoClient;
        this.modelResolver = modelResolver;
    }

    @Override
    public String type() {
        return "TTS";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        Map<String, Object> params = context.params();
        String text = string(params.get("text"));
        if (!StringUtils.hasText(text)) {
            throw new WorkflowStepException("TTS_TEXT_EMPTY", "配音文本为空", false);
        }
        String voiceId = modelResolver.voiceId(string(params.get("voiceId")));
        context.report("正在合成语音");
        String audioUrl = mimoClient.synthesizeSpeech(text, voiceId, MimoClient.MODEL_TTS_PRESET,
                null, null, Map.of());
        if (!StringUtils.hasText(audioUrl)) {
            throw new WorkflowStepException("TTS_FAILED", "语音合成未返回音频地址", true);
        }
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("audio", audioUrl);
        outputs.put("audioUrl", audioUrl);
        WorkflowArtifactDraft draft = WorkflowArtifactDraft.audio("口播音频", audioUrl);
        draft.getMeta().put("text", text);
        draft.getMeta().put("voiceId", voiceId);
        WorkflowStepResult result = WorkflowStepResult.of(outputs, List.of(draft));
        result.setMessage("语音合成完成");
        return result;
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
