package com.marketing.generator.service.task;

import com.marketing.generator.dto.TaskBreakdownResultVO;
import com.marketing.generator.dto.TaskBreakdownResultVO.SubTask;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class TaskBreakdownService {

    private static final String SYSTEM_PROMPT =
            "你是一位资深的项目管理和任务拆解专家，擅长将复杂任务分解为可执行的子任务。\n\n" +
            "你的任务是将用户描述的任务拆解为清晰的子任务列表，每个子任务都有明确的描述、预估时间和难度。\n\n" +
            "拆解原则：\n" +
            "1. **MECE 原则**：子任务之间相互独立，完全穷尽\n" +
            "2. **合理粒度**：每个子任务可在 1-4 小时内完成\n" +
            "3. **依赖清晰**：标注子任务之间的依赖关系\n" +
            "4. **可执行性**：每个子任务都有明确的完成标准\n" +
            "5. **风险评估**：标注难点和注意事项\n\n" +
            "输出格式要求：\n" +
            "1. 每个子任务必须有唯一 ID（如 T1、T2），依赖关系使用子任务 ID 引用，不要用数组下标。\n" +
            "2. 每个子任务必须有完成标准（completionCriteria）与风险/注意事项（risks）。\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "{\n" +
            "  \"taskTitle\": \"任务标题\",\n" +
            "  \"summary\": \"任务概述（1-2句话）\",\n" +
            "  \"subTasks\": [\n" +
            "    {\n" +
            "      \"id\": \"T1\",\n" +
            "      \"step\": 1,\n" +
            "      \"name\": \"子任务名称\",\n" +
            "      \"description\": \"详细描述\",\n" +
            "      \"estimatedTime\": \"30分钟\",\n" +
            "      \"difficulty\": \"easy|medium|hard\",\n" +
            "      \"dependencies\": [\"T0\"],\n" +
            "      \"completionCriteria\": \"完成标准\",\n" +
            "      \"risks\": \"风险或注意事项\"\n" +
            "    }\n" +
            "  ],\n" +
            "  \"executionOrder\": \"执行顺序说明\",\n" +
            "  \"estimatedDuration\": \"总预估时间\",\n" +
            "  \"requiredSkills\": [\"技能1\"],\n" +
            "  \"notes\": [\"注意事项1\"]\n" +
            "}";

    private static final String USER_PROMPT_TEMPLATE =
            "任务描述：%s\n\n" +
            "%s\n" +
            "请将上述任务拆解为可执行的子任务。";

    private final DeepSeekClient deepSeekClient;

    public TaskBreakdownService(DeepSeekClient deepSeekClient) {
        this.deepSeekClient = deepSeekClient;
    }

    public TaskBreakdownResultVO breakdown(String taskTitle, String taskDescription) {
        String contextInfo = "";
        if (taskTitle != null && !taskTitle.isBlank()) {
            contextInfo = "任务标题：" + taskTitle + "\n\n";
        }

        String userPrompt = String.format(USER_PROMPT_TEMPLATE,
                taskDescription != null ? taskDescription : taskTitle,
                contextInfo);

        log.info("开始拆解任务: {}", taskTitle);
        String llmResponse = deepSeekClient.chatPro(SYSTEM_PROMPT, userPrompt);

        return parseBreakdownResult(llmResponse);
    }

    private TaskBreakdownResultVO parseBreakdownResult(String response) {
        try {
            String jsonStr = response.trim();
            if (jsonStr.startsWith("```")) {
                jsonStr = jsonStr.replaceAll("^```(json)?\\s*", "")
                        .replaceAll("\\s*```$", "")
                        .trim();
            }

            cn.hutool.json.JSONObject json = new cn.hutool.json.JSONObject(jsonStr);

            List<SubTask> subTasks = new ArrayList<>();
            cn.hutool.json.JSONArray subTasksArray = json.getJSONArray("subTasks");
            if (subTasksArray != null) {
                for (int i = 0; i < subTasksArray.size(); i++) {
                    cn.hutool.json.JSONObject stJson = subTasksArray.getJSONObject(i);
                    List<String> deps = new ArrayList<>();
                    cn.hutool.json.JSONArray depsArray = stJson.getJSONArray("dependencies");
                    if (depsArray != null) {
                        for (int j = 0; j < depsArray.size(); j++) {
                            deps.add(depsArray.getStr(j));
                        }
                    }
                    subTasks.add(SubTask.builder()
                            .id(stJson.getStr("id"))
                            .step(stJson.getInt("step"))
                            .name(stJson.getStr("name"))
                            .description(stJson.getStr("description"))
                            .estimatedTime(stJson.getStr("estimatedTime"))
                            .difficulty(stJson.getStr("difficulty"))
                            .dependencies(deps)
                            .completionCriteria(stJson.getStr("completionCriteria"))
                            .risks(stJson.getStr("risks"))
                            .build());
                }
            }

            List<String> requiredSkills = parseStringArray(json, "requiredSkills");
            List<String> notes = parseStringArray(json, "notes");

            return TaskBreakdownResultVO.builder()
                    .taskTitle(json.getStr("taskTitle"))
                    .summary(json.getStr("summary"))
                    .subTasks(subTasks)
                    .executionOrder(json.getStr("executionOrder"))
                    .estimatedDuration(json.getStr("estimatedDuration"))
                    .requiredSkills(requiredSkills)
                    .notes(notes)
                    .build();

        } catch (Exception e) {
            log.warn("解析任务拆解结果失败: {}", e.getMessage());
            return TaskBreakdownResultVO.builder()
                    .taskTitle("解析失败")
                    .summary("任务拆解结果解析失败，请重试")
                    .subTasks(new ArrayList<>())
                    .executionOrder("")
                    .estimatedDuration("")
                    .requiredSkills(new ArrayList<>())
                    .notes(List.of("请重试或简化任务描述"))
                    .build();
        }
    }

    private List<String> parseStringArray(cn.hutool.json.JSONObject json, String key) {
        List<String> result = new ArrayList<>();
        cn.hutool.json.JSONArray arr = json.getJSONArray(key);
        if (arr != null) {
            for (int i = 0; i < arr.size(); i++) {
                result.add(arr.getStr(i));
            }
        }
        return result;
    }
}