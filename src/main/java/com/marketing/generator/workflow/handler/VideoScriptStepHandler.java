package com.marketing.generator.workflow.handler;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.dto.VideoScriptResponse;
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
 * 视频分镜脚本步骤：复用 VideoAgentService 的分镜分析能力。
 */
@Component
public class VideoScriptStepHandler implements WorkflowStepHandler {

    private final VideoAgentService videoAgentService;
    private final WorkflowModelResolver modelResolver;

    public VideoScriptStepHandler(VideoAgentService videoAgentService,
                                  WorkflowModelResolver modelResolver) {
        this.videoAgentService = videoAgentService;
        this.modelResolver = modelResolver;
    }

    @Override
    public String type() {
        return "VIDEO_SCRIPT";
    }

    @Override
    public WorkflowStepResult execute(WorkflowStepContext context) {
        SysLlmModel videoModel = modelResolver.videoModel();
        int duration = context.inputInt("duration", 30);
        String topic = firstNonBlank(context.inputString("productName"), context.inputString("topic"),
                context.getStepDef().getName());
        String llmModel = modelResolver.textModelCode();
        context.report("正在生成分镜脚本");
        VideoScriptResponse script = videoAgentService.analyzeTopic(
                null, videoModel.getId(), topic, duration, llmModel,
                null, null, null, false);
        if (script == null || script.getShots() == null || script.getShots().isEmpty()) {
            throw new WorkflowStepException("SCRIPT_EMPTY", "分镜脚本为空", true);
        }

        List<Map<String, Object>> shots = toShotMaps(script.getShots());
        StringBuilder narration = new StringBuilder();
        StringBuilder readable = new StringBuilder();
        readable.append("# ").append(script.getTitle() == null ? "分镜脚本" : script.getTitle()).append("\n\n");
        if (StringUtils.hasText(script.getDescription())) {
            readable.append(script.getDescription()).append("\n\n");
        }
        readable.append("## 分镜\n\n");
        int index = 1;
        for (Map<String, Object> shot : shots) {
            if (StringUtils.hasText(String.valueOf(shot.get("narration")))) {
                narration.append(shot.get("narration")).append("\n");
            }
            readable.append(index).append(". ").append(shot.get("duration")).append("s · ")
                    .append(shot.get("scene")).append("\n");
            readable.append("   - 画面：").append(firstNonBlank(String.valueOf(shot.get("action")),
                    String.valueOf(shot.get("imagePrompt")))).append("\n");
            readable.append("   - 口播：").append(shot.get("narration")).append("\n");
            index++;
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put("script", JSONUtil.toJsonStr(script));
        outputs.put("shots", shots);
        outputs.put("narration", narration.toString());
        outputs.put("title", script.getTitle());
        outputs.put("description", script.getDescription());
        outputs.put("totalDuration", script.getTotalDuration());

        List<WorkflowArtifactDraft> artifacts = new ArrayList<>();
        artifacts.add(WorkflowArtifactDraft.text("分镜脚本", readable.toString()));
        WorkflowStepResult result = WorkflowStepResult.of(outputs, artifacts);
        result.setMessage("分镜脚本生成完成");
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> toShotMaps(List<VideoScriptResponse.Shot> shots) {
        JSONArray array = JSONUtil.parseArray(JSONUtil.toJsonStr(shots));
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : array) {
            JSONObject obj = (JSONObject) item;
            result.add(obj.toBean(Map.class));
        }
        return result;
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
