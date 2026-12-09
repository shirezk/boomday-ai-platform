package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AdAgentRequest;
import com.marketing.generator.dto.AdAgentResultVO;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 广告素材生成 Agent（Plan-Execute 编排）
 *
 * 将一个产品广告 brief，通过多阶段串行编排自动完成：
 * 1. 需求理解：解析产品与人群，提炼核心痛点与价值主张
 * 2. 创意策略：制定大创意、调性、切入钩子与内容支柱
 * 3. 广告文案：基于策略生成多版投放文案
 * 4. 视频脚本与分镜：产出可拍摄脚本、分镜表与逐镜视频提示词，并给出投放建议
 *
 * 每个阶段的结构化输出作为下一阶段的输入上下文，形成 Agent 编排链路。
 */
@Slf4j
@Service
public class AdCreativeAgentService {

    private final DeepSeekClient deepSeekClient;
    private final GenTaskService genTaskService;
    private final ObjectProvider<AdCreativeAgentService> selfProvider;

    public AdCreativeAgentService(DeepSeekClient deepSeekClient, GenTaskService genTaskService,
                                  ObjectProvider<AdCreativeAgentService> selfProvider) {
        this.deepSeekClient = deepSeekClient;
        this.genTaskService = genTaskService;
        this.selfProvider = selfProvider;
    }

    /**
     * 异步提交：立即创建历史任务并返回 taskId，编排在后台线程执行。
     * 前端凭 taskId 轮询任务详情获取结果，避免长耗时导致网关超时。
     */
    public Long submit(AdAgentRequest req, Long userId) {
        validate(req);
        Long taskId = createHistoryTask(req, userId);
        if (taskId == null) {
            throw new BusinessException(500, "创建广告任务失败，请重试");
        }
        selfProvider.getObject().runAsync(req, taskId);
        return taskId;
    }

    @Async("videoTaskExecutor")
    public void runAsync(AdAgentRequest req, Long taskId) {
        try {
            AdAgentResultVO result = execute(req, taskId);
            GenerateResult gr = GenerateResult.builder()
                    .platform("广告创意")
                    .content(toMarkdown(result))
                    .build();
            genTaskService.markSuccess(taskId, gr);
            log.info("广告Agent异步完成, taskId={}", taskId);
        } catch (Exception e) {
            log.error("广告Agent异步执行失败, taskId={}", taskId, e);
            try {
                genTaskService.markFailed(taskId, e.getMessage());
            } catch (Exception ex) {
                log.error("广告Agent标记失败异常, taskId={}", taskId, ex);
            }
        }
    }

    public AdAgentResultVO run(AdAgentRequest req) {
        return run(req, null);
    }

    public AdAgentResultVO run(AdAgentRequest req, Long userId) {
        validate(req);

        Long taskId = null;
        if (userId != null) {
            taskId = createHistoryTask(req, userId);
        }

        try {
            AdAgentResultVO result = execute(req, taskId);
            if (taskId != null) {
                GenerateResult gr = GenerateResult.builder()
                        .platform("广告创意")
                        .content(toMarkdown(result))
                        .build();
                try {
                    genTaskService.markSuccess(taskId, gr);
                } catch (Exception e) {
                    log.error("广告Agent结果落库失败, taskId={}", taskId, e);
                }
            }
            return result;
        } catch (RuntimeException e) {
            if (taskId != null) {
                try {
                    genTaskService.markFailed(taskId, e.getMessage());
                } catch (Exception ex) {
                    log.error("广告Agent标记失败异常, taskId={}", taskId, ex);
                }
            }
            throw e;
        }
    }

    private AdAgentResultVO execute(AdAgentRequest req, Long taskId) {
        AdAgentResultVO result = new AdAgentResultVO();
        result.setTaskId(taskId);
        result.setProductName(req.getProductName());
        result.setTargetAudience(req.getTargetAudience());
        List<AdAgentResultVO.AgentStep> steps = new ArrayList<>();
        result.setSteps(steps);

        JSONObject demandJson = stepUnderstandDemand(req, steps, result);
        JSONObject strategyJson = stepCreativeStrategy(req, demandJson, steps, result);
        stepAdCopies(req, demandJson, strategyJson, steps, result);
        stepScriptAndStoryboard(req, demandJson, strategyJson, steps, result);
        return result;
    }

    private Long createHistoryTask(AdAgentRequest req, Long userId) {
        try {
            GenerateRequest gr = new GenerateRequest();
            gr.setModule("ad_agent");
            gr.setTaskType("ad_creative_agent");
            gr.setPlatform("广告创意");
            gr.setBrand(req.getProductName());
            gr.setUserPrompt(buildBriefSummary(req));
            return genTaskService.createTask(userId, gr);
        } catch (Exception e) {
            log.error("广告Agent创建历史任务失败", e);
            return null;
        }
    }

    private String buildBriefSummary(AdAgentRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append("产品：").append(req.getProductName());
        if (req.getSellingPoints() != null) {
            sb.append(" | 卖点：").append(req.getSellingPoints());
        }
        if (req.getTargetAudience() != null) {
            sb.append(" | 人群：").append(req.getTargetAudience());
        }
        return sb.toString();
    }

    private void validate(AdAgentRequest req) {
        if (req.getProductName() == null || req.getProductName().isBlank()) {
            throw new BusinessException(400, "产品名称不能为空");
        }
        if (req.getSellingPoints() == null || req.getSellingPoints().isBlank()) {
            throw new BusinessException(400, "核心卖点不能为空");
        }
        if (req.getTargetAudience() == null || req.getTargetAudience().isBlank()) {
            throw new BusinessException(400, "目标人群不能为空");
        }
    }

    private JSONObject stepUnderstandDemand(AdAgentRequest req, List<AdAgentResultVO.AgentStep> steps,
                                            AdAgentResultVO result) {
        String system = "你是资深广告策略分析师。请深入分析产品与目标人群。\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "字段：core_problem（80字以内）、audience_portrait（120字以内）、"
                + "pain_points（3-5条）、value_proposition（80字以内）。\n" +
                "{\"core_problem\":\"\",\"audience_portrait\":\"\",\"pain_points\":[],\"value_proposition\":\"\"}";
        StringBuilder user = new StringBuilder();
        user.append("请分析以下产品的广告需求：\n");
        user.append("产品名称：").append(req.getProductName()).append("\n");
        user.append("产品品类：").append(nvl(req.getCategory(), "未指定")).append("\n");
        user.append("核心卖点：").append(req.getSellingPoints()).append("\n");
        user.append("目标人群：").append(req.getTargetAudience()).append("\n");
        user.append("营销目标：").append(nvl(req.getMarketingGoal(), "提升转化")).append("\n");
        user.append("投放平台：").append(nvl(req.getPlatform(), "抖音")).append("\n");
        user.append("\n直接输出JSON。");

        JSONObject obj = callJson(system, user.toString(), "需求理解");

        AdAgentResultVO.DemandInsight demand = new AdAgentResultVO.DemandInsight();
        demand.setCoreProblem(obj.getStr("core_problem", ""));
        demand.setAudiencePortrait(obj.getStr("audience_portrait", req.getTargetAudience()));
        demand.setPainPoints(toStringList(obj.getJSONArray("pain_points")));
        demand.setValueProposition(obj.getStr("value_proposition", ""));
        result.setDemand(demand);

        steps.add(new AdAgentResultVO.AgentStep(1, "需求理解", "done",
                "提炼核心问题与" + demand.getPainPoints().size() + "个痛点，明确价值主张"));
        return obj;
    }

    private JSONObject stepCreativeStrategy(AdAgentRequest req, JSONObject demandJson,
                                            List<AdAgentResultVO.AgentStep> steps, AdAgentResultVO result) {
        String system = "你是广告创意总监。基于需求分析制定广告创意策略。\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "字段：big_idea（一句话，40字以内）、tone（20字以内）、hook_angle（40字以内）、"
                + "content_pillars（3-5条）。\n" +
                "{\"big_idea\":\"\",\"tone\":\"\",\"hook_angle\":\"\",\"content_pillars\":[]}";
        String user = "产品：" + req.getProductName() + "\n"
                + "投放平台：" + nvl(req.getPlatform(), "抖音") + "\n"
                + "需求分析结果：\n" + demandJson.toString() + "\n\n"
                + "请制定适配该平台的广告创意策略。";

        JSONObject obj = callJson(system, user, "创意策略");

        AdAgentResultVO.CreativeStrategy strategy = new AdAgentResultVO.CreativeStrategy();
        strategy.setBigIdea(obj.getStr("big_idea", ""));
        strategy.setTone(obj.getStr("tone", ""));
        strategy.setHookAngle(obj.getStr("hook_angle", ""));
        strategy.setContentPillars(toStringList(obj.getJSONArray("content_pillars")));
        result.setStrategy(strategy);

        steps.add(new AdAgentResultVO.AgentStep(2, "创意策略", "done",
                "确定大创意与" + strategy.getContentPillars().size() + "个内容支柱，调性：" + strategy.getTone()));
        return obj;
    }

    private void stepAdCopies(AdAgentRequest req, JSONObject demandJson, JSONObject strategyJson,
                              List<AdAgentResultVO.AgentStep> steps, AdAgentResultVO result) {
        String system = "你是广告文案专家。基于创意策略生成3版可直接投放的短视频广告文案。\n" +
                "每版文案控制在80字内，风格各异（情感共鸣版/利益驱动版/悬念反转版）。\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\"copies\":[\"文案1\",\"文案2\",\"文案3\"]}";
        String user = "产品：" + req.getProductName() + "\n"
                + "核心卖点：" + req.getSellingPoints() + "\n"
                + "需求核心问题：" + demandJson.getStr("core_problem", "") + "\n"
                + "核心痛点：" + demandJson.getJSONArray("pain_points") + "\n"
                + "大创意：" + strategyJson.getStr("big_idea", "") + "\n"
                + "调性：" + strategyJson.getStr("tone", "") + "\n"
                + "切入钩子：" + strategyJson.getStr("hook_angle", "") + "\n\n"
                + "请生成3版差异化广告文案。";

        JSONObject obj = callJson(system, user, "广告文案");
        List<String> copies = toStringList(obj.getJSONArray("copies"));
        result.setAdCopies(copies);

        steps.add(new AdAgentResultVO.AgentStep(3, "广告文案", "done",
                "生成" + copies.size() + "版差异化投放文案"));
    }

    private void stepScriptAndStoryboard(AdAgentRequest req, JSONObject demandJson, JSONObject strategyJson,
                                         List<AdAgentResultVO.AgentStep> steps, AdAgentResultVO result) {
        int duration = req.getDuration() != null ? req.getDuration() : 30;
        String system = "你是短视频广告导演，精通分镜设计与AI视频提示词工程。\n" +
                "基于创意策略产出可拍摄的视频脚本、分镜表、逐镜AI视频提示词，以及投放建议。\n" +
                "视频提示词为英文，遵循 Subject+Movement+Scene+Shot+Light+Atmosphere 公式，控制在512字符内。\n" +
                "分镜遵循黄金叙事结构：痛点切入→产品展示→痛点解决。\n" +
                "脚本不超过800字，分镜3-8个，投放建议3-5条。\n" +
                PromptPolicy.COMPLIANCE + "\n" +
                PromptPolicy.OUTPUT_LANGUAGE + "\n" +
                PromptPolicy.JSON_ONLY + "\n" +
                "{\"script\":\"完整Markdown脚本，含三幕结构标注\","
                + "\"storyboard\":[{\"shot\":1,\"duration\":\"0-3s\",\"scene\":\"画面描述\","
                + "\"camera_language\":\"景别+运镜\",\"voiceover\":\"旁白/字幕\","
                + "\"video_prompt\":\"英文AI视频提示词\"}],"
                + "\"main_video_prompt\":\"整体主视频英文提示词\","
                + "\"delivery_suggestions\":[\"投放建议\"]}";
        String user = "产品：" + req.getProductName() + "\n"
                + "视频时长：" + duration + "秒\n"
                + "投放平台：" + nvl(req.getPlatform(), "抖音") + "\n"
                + "投放预算：" + nvl(req.getBudget(), "未指定") + "\n"
                + "核心痛点：" + demandJson.getJSONArray("pain_points") + "\n"
                + "价值主张：" + demandJson.getStr("value_proposition", "") + "\n"
                + "大创意：" + strategyJson.getStr("big_idea", "") + "\n"
                + "调性：" + strategyJson.getStr("tone", "") + "\n"
                + "内容支柱：" + strategyJson.getJSONArray("content_pillars") + "\n"
                + (req.getExtraRequirement() != null && !req.getExtraRequirement().isBlank()
                    ? "额外要求：" + req.getExtraRequirement() + "\n" : "")
                + "\n请产出脚本、分镜表、逐镜提示词与投放建议。";

        JSONObject obj = callJson(system, user, "脚本分镜");
        result.setVideoScript(obj.getStr("script", ""));
        result.setVideoPrompt(obj.getStr("main_video_prompt", ""));
        result.setDeliverySuggestions(toStringList(obj.getJSONArray("delivery_suggestions")));

        List<AdAgentResultVO.StoryboardShot> shots = new ArrayList<>();
        JSONArray sbArr = obj.getJSONArray("storyboard");
        if (sbArr != null) {
            for (Object o : sbArr) {
                if (o == null) continue;
                JSONObject s = (JSONObject) o;
                AdAgentResultVO.StoryboardShot shot = new AdAgentResultVO.StoryboardShot();
                shot.setShot(s.getInt("shot", shots.size() + 1));
                shot.setDuration(s.getStr("duration", ""));
                shot.setScene(s.getStr("scene", ""));
                shot.setCameraLanguage(s.getStr("camera_language", ""));
                shot.setVoiceover(s.getStr("voiceover", ""));
                shot.setVideoPrompt(s.getStr("video_prompt", ""));
                shots.add(shot);
            }
        }
        result.setStoryboard(shots);

        steps.add(new AdAgentResultVO.AgentStep(4, "脚本分镜", "done",
                "产出" + shots.size() + "个分镜与" + result.getDeliverySuggestions().size() + "条投放建议"));
    }

    private JSONObject callJson(String system, String user, String stageName) {
        String raw;
        try {
            raw = deepSeekClient.chatPro(system, user);
        } catch (Exception e) {
            log.error("广告Agent[{}]阶段调用LLM失败", stageName, e);
            throw new BusinessException(500, stageName + "阶段生成失败：" + e.getMessage());
        }
        try {
            return JSONUtil.parseObj(extractJson(raw));
        } catch (Exception e) {
            log.warn("广告Agent[{}]阶段解析JSON失败, raw={}", stageName, raw, e);
            throw new BusinessException(500, stageName + "阶段返回格式异常，请重试");
        }
    }

    private String extractJson(String raw) {
        if (raw == null) return "{}";
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int start = trimmed.indexOf('\n');
            if (start != -1) trimmed = trimmed.substring(start + 1);
            int end = trimmed.lastIndexOf("```");
            if (end != -1) trimmed = trimmed.substring(0, end);
            trimmed = trimmed.trim();
        }
        int first = trimmed.indexOf('{');
        int last = trimmed.lastIndexOf('}');
        if (first != -1 && last != -1 && last > first) {
            return trimmed.substring(first, last + 1);
        }
        return trimmed;
    }

    private List<String> toStringList(JSONArray arr) {
        List<String> list = new ArrayList<>();
        if (arr != null) {
            for (Object o : arr) {
                if (o != null) list.add(o.toString());
            }
        }
        return list;
    }

    private String nvl(String s, String def) {
        return s == null || s.isBlank() ? def : s;
    }

    private String toMarkdown(AdAgentResultVO r) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 广告素材包：").append(nvl(r.getProductName(), "")).append("\n\n");

        if (r.getDemand() != null) {
            AdAgentResultVO.DemandInsight d = r.getDemand();
            sb.append("## 一、需求洞察\n\n");
            sb.append("- **核心问题**：").append(nvl(d.getCoreProblem(), "")).append("\n");
            sb.append("- **人群画像**：").append(nvl(d.getAudiencePortrait(), "")).append("\n");
            if (d.getPainPoints() != null && !d.getPainPoints().isEmpty()) {
                sb.append("- **核心痛点**：").append(String.join("、", d.getPainPoints())).append("\n");
            }
            sb.append("- **价值主张**：").append(nvl(d.getValueProposition(), "")).append("\n\n");
        }

        if (r.getStrategy() != null) {
            AdAgentResultVO.CreativeStrategy s = r.getStrategy();
            sb.append("## 二、创意策略\n\n");
            sb.append("- **大创意**：").append(nvl(s.getBigIdea(), "")).append("\n");
            sb.append("- **内容调性**：").append(nvl(s.getTone(), "")).append("\n");
            sb.append("- **切入钩子**：").append(nvl(s.getHookAngle(), "")).append("\n");
            if (s.getContentPillars() != null && !s.getContentPillars().isEmpty()) {
                sb.append("- **内容支柱**：").append(String.join("、", s.getContentPillars())).append("\n");
            }
            sb.append("\n");
        }

        if (r.getAdCopies() != null && !r.getAdCopies().isEmpty()) {
            sb.append("## 三、广告文案\n\n");
            int i = 1;
            for (String copy : r.getAdCopies()) {
                sb.append(i++).append(". ").append(copy).append("\n");
            }
            sb.append("\n");
        }

        if (r.getVideoScript() != null && !r.getVideoScript().isBlank()) {
            sb.append("## 四、视频脚本\n\n");
            sb.append(r.getVideoScript()).append("\n\n");
        }

        if (r.getStoryboard() != null && !r.getStoryboard().isEmpty()) {
            sb.append("## 五、分镜表\n\n");
            sb.append("| 镜号 | 时长 | 画面 | 镜头语言 | 旁白 | 视频提示词 |\n");
            sb.append("| --- | --- | --- | --- | --- | --- |\n");
            for (AdAgentResultVO.StoryboardShot shot : r.getStoryboard()) {
                sb.append("| ").append(shot.getShot())
                        .append(" | ").append(mdCell(shot.getDuration()))
                        .append(" | ").append(mdCell(shot.getScene()))
                        .append(" | ").append(mdCell(shot.getCameraLanguage()))
                        .append(" | ").append(mdCell(shot.getVoiceover()))
                        .append(" | ").append(mdCell(shot.getVideoPrompt()))
                        .append(" |\n");
            }
            sb.append("\n");
        }

        if (r.getVideoPrompt() != null && !r.getVideoPrompt().isBlank()) {
            sb.append("## 六、通用视频提示词\n\n");
            sb.append("```\n").append(r.getVideoPrompt()).append("\n```\n\n");
        }

        if (r.getDeliverySuggestions() != null && !r.getDeliverySuggestions().isEmpty()) {
            sb.append("## 七、投放建议\n\n");
            for (String s : r.getDeliverySuggestions()) {
                sb.append("- ").append(s).append("\n");
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    private String mdCell(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("|", "\\|").replace("\n", " ");
    }
}
