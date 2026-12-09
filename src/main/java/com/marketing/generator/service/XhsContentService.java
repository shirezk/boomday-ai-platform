package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.XhsCoverPlanRequest;
import com.marketing.generator.dto.XhsPinnedCommentRequest;
import com.marketing.generator.dto.XhsReviewRequest;
import com.marketing.generator.dto.XhsReviewResult;
import com.marketing.generator.dto.XhsRewriteRequest;
import com.marketing.generator.dto.XhsTopicPlanRequest;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 小红书内容工作台：发布前质检、改写、选题简报、封面策划、置顶评论。
 * <p>
 * 规则检测由 {@link XhsRuleEngine} 完成，语义评分与生成由 DeepSeek 补充；
 * 所有能力均按功能编码计费并写入任务历史。
 */
@Slf4j
@Service
public class XhsContentService {

    private static final String MODULE = "xhs";
    private static final String MODEL = DeepSeekClient.MODEL_FLASH;

    private static final String FEATURE_REVIEW = "xhs_review";
    private static final String FEATURE_REWRITE = "xhs_rewrite";
    private static final String FEATURE_TOPIC = "xhs_topic_plan";
    private static final String FEATURE_COVER = "xhs_cover_plan";
    private static final String FEATURE_PINNED = "xhs_pinned_comment";

    private static final String REVIEW_SYSTEM =
            "你是小红书内容质检专家，熟悉平台社区规范与流量机制。只输出严格 JSON，不要 markdown 代码块。\n"
            + "评分锚点：\n"
            + "- 90-100：五项标题全部成立，正文有硬信息与真实体验，CTA 安全，可直接发布\n"
            + "- 75-89：主体达标，但 1-2 项存在空泛、节奏或信息密度不足\n"
            + "- 60-74：能发布但明显泛化，缺硬信息或存在 AI 腔\n"
            + "- 60 以下：标题或正文不成立，或命中合规红线\n"
            + "评分规则：\n"
            + "1. 标题五维，每项 20 分：语义清晰度、痛点关联、搜索词前置、情绪钩子、利益承诺。标题不超过 20 字。\n"
            + "2. 内容质量 8 项：前40字具体场景、第一人称、有意外或踩坑、正文字数合适、硬信息≥3、段落节奏、CTA开放提问、去掉CTA仍有价值。\n"
            + "3. 去AI痕迹：检查句式雷同、首先/其次/最后等过渡词、排比过多、段首都是总结句、emoji堆叠。\n"
            + "4. 合规：诱导互动、站外导流、极限词、医疗功效、迷信玄学、种草夸大。命中红线 blocked=true。\n"
            + "5. 每条扣分说明必须引用原文片段，指出具体位置，不要只给结论。\n"
            + "输出格式："
            + "{\"title\":{\"score\":0,\"dimensions\":[{\"name\":\"\",\"score\":0,\"comment\":\"\",\"evidence\":\"\"}],\"issues\":[\"\"],\"rewrites\":[\"\"]},"
            + "\"quality\":{\"passed\":0,\"total\":8,\"checklist\":[{\"name\":\"\",\"passed\":true,\"tip\":\"\"}],\"ces\":0,\"formatType\":\"\"},"
            + "\"humanize\":{\"score\":0,\"issues\":[\"\"]},"
            + "\"compliance\":{\"blocked\":false,\"hits\":[{\"word\":\"\",\"type\":\"\",\"suggestion\":\"\"}],\"safeCtas\":[\"\"]},"
            + "\"suggestions\":[\"\"],\"summary\":\"\"}";

    private static final String REWRITE_SYSTEM =
            "你是小红书爆款内容改写专家。只输出严格 JSON，不要 markdown 代码块。\n"
            + "要求：\n"
            + "1. 保留原文事实、数字、时间与真实体验，不得新增未提供的经历或数据。\n"
            + "2. 标题不超过 20 字，核心搜索词尽量靠前，像一个真人当下的脱口而出，不要文案腔。\n"
            + "3. 正文口语化，前 40 字给具体场景/人物/数字，长短句混合，不要「首先/其次/最后」等 AI 腔。\n"
            + "4. 删除诱导互动、站外导流、极限词、医疗功效等红线话术，CTA 改成开放讨论式提问。\n"
            + "5. 标签 6-10 个，与标题正文共用核心关键词，并包含 #AI辅助创作。\n"
            + "6. changes 必须列出删改点，并注明保留了哪些原文事实。\n"
            + "输出格式：{\"title\":\"\",\"body\":\"\",\"tags\":[\"\"],\"changes\":[\"\"]}";

    private static final String TOPIC_SYSTEM =
            "你是小红书选题策划专家。只输出严格 JSON，不要 markdown 代码块。\n"
            + "先回答选题三问：写给谁、TA 在搜什么、看完能带走什么。\n"
            + "输出格式："
            + "{\"brief\":{\"coreQuestion\":\"\",\"targetAudience\":\"\",\"mainKeyword\":\"\",\"auxKeywords\":[\"\"],"
            + "\"hardInfoPoints\":[\"\"],\"emotionTurn\":\"\",\"materialNeeds\":[\"\"],\"differentiation\":\"\"},"
            + "\"topics\":[{\"title\":\"\",\"angle\":\"\",\"format\":\"搜索承接|信任建设|互动话题|场景种草|转化引导\",\"why\":\"\"}],"
            + "\"matrix\":[{\"day\":\"第1天\",\"type\":\"\",\"topic\":\"\"}]}";

    private static final String COVER_SYSTEM =
            "你是小红书封面策划专家。只输出严格 JSON，不要 markdown 代码块。\n"
            + "封面要在 0.8 秒内传递信息，与标题互补，优先浅色便签/实拍感，避免深色营销海报感。\n"
            + "输出格式：{\"coverType\":\"\",\"mainText\":\"\",\"subText\":\"\",\"composition\":\"\","
            + "\"colors\":\"\",\"imagePrompt\":\"\",\"tips\":[\"\"]}";

    private static final String PINNED_SYSTEM =
            "你是小红书运营专家。只输出严格 JSON，不要 markdown 代码块。\n"
            + "写一条发布后立即使用的置顶评论：30 字以上，补充正文没说的实用信息，像真人回复，不诱导互动。\n"
            + "输出格式：{\"comment\":\"\",\"tips\":[\"\"]}";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final XhsRuleEngine ruleEngine;

    public XhsContentService(DeepSeekClient deepSeekClient,
                             PointsService pointsService,
                             FeaturePointsService featurePointsService,
                             GenTaskService genTaskService,
                             XhsRuleEngine ruleEngine) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.ruleEngine = ruleEngine;
    }

    /* ==================== 发布前质检 ==================== */

    public XhsReviewResult review(Long userId, XhsReviewRequest req) {
        validate(req == null ? null : req.getTitle(), req == null ? null : req.getBody(), "标题或正文不能为空");
        Long taskId = deductAndTask(userId, FEATURE_REVIEW, "xhs_review", "小红书发布前质检",
                "小红书", req.getTitle());
        XhsReviewResult ruleResult = ruleEngine.review(req);
        try {
            String content = chat(REVIEW_SYSTEM, buildReviewUser(req), "小红书质检");
            XhsReviewResult merged = mergeReview(ruleResult, content);
            markTaskSuccess(taskId, reviewText(merged));
            return merged;
        } catch (Exception e) {
            log.warn("小红书质检 AI 评分失败，返回规则结果: {}", e.getMessage());
            ruleResult.setSummary(ruleResult.getSummary() + "（AI 深度评分暂不可用，已返回规则检测结果）");
            markTaskSuccess(taskId, reviewText(ruleResult));
            return ruleResult;
        }
    }

    /* ==================== 一键改写 ==================== */

    public Map<String, Object> rewrite(Long userId, XhsRewriteRequest req) {
        validate(req == null ? null : req.getTitle(), req == null ? null : req.getBody(), "标题或正文不能为空");
        Long taskId = deductAndTask(userId, FEATURE_REWRITE, "xhs_rewrite", "小红书内容改写",
                "小红书", req.getTitle());
        try {
            String focus = req.getFocus() == null || req.getFocus().isBlank() ? "all" : req.getFocus();
            StringBuilder user = new StringBuilder();
            user.append("改写重点：").append(focus).append("\n");
            if (req.getScene() != null) {
                user.append("内容场景：").append(req.getScene()).append("\n");
            }
            if (req.getKeyword() != null) {
                user.append("核心搜索词：").append(req.getKeyword()).append("\n");
            }
            user.append("原标题：").append(safe(req.getTitle())).append("\n");
            user.append("原正文：\n").append(safe(req.getBody())).append("\n");
            if (req.getTags() != null && !req.getTags().isEmpty()) {
                user.append("原标签：").append(String.join("、", req.getTags())).append("\n");
            }
            JSONObject json = parseObject(chat(REWRITE_SYSTEM, user.toString(), "小红书改写"));
            String title = ensureTitle(json.getStr("title", req.getTitle()));
            String body = json.getStr("body", req.getBody());
            List<String> tags = normalizeTags(json.getJSONArray("tags"));
            List<String> changes = toStringList(json.getJSONArray("changes"));
            markTaskSuccess(taskId, rewriteText(title, body, tags, changes));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("title", title);
            result.put("body", body);
            result.put("tags", tags);
            result.put("changes", changes);
            return result;
        } catch (BusinessException e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        } catch (Exception e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw new BusinessException(500, "小红书内容改写失败: " + e.getMessage());
        }
    }

    /* ==================== 选题简报 ==================== */

    public Map<String, Object> topicPlan(Long userId, XhsTopicPlanRequest req) {
        validate(req == null ? null : req.getBrand(), req == null ? null : req.getProduct(), "品牌和产品不能为空");
        Long taskId = deductAndTask(userId, FEATURE_TOPIC, "xhs_topic_plan", "小红书选题简报",
                "小红书", req.getBrand());
        try {
            StringBuilder user = new StringBuilder();
            user.append("品牌：").append(req.getBrand()).append("\n");
            user.append("产品/主题：").append(req.getProduct()).append("\n");
            if (req.getTargetUser() != null) {
                user.append("目标用户：").append(req.getTargetUser()).append("\n");
            }
            if (req.getScene() != null) {
                user.append("内容场景：").append(req.getScene()).append("\n");
            }
            if (req.getKeyword() != null) {
                user.append("核心关键词：").append(req.getKeyword()).append("\n");
            }
            if (req.getExtra() != null) {
                user.append("补充要求：").append(req.getExtra()).append("\n");
            }
            user.append("请输出 5 个选题方向与 10 天选题矩阵。");
            JSONObject json = parseObject(chat(TOPIC_SYSTEM, user.toString(), "小红书选题简报"));
            markTaskSuccess(taskId, topicPlanText(json));
            return json;
        } catch (BusinessException e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        } catch (Exception e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw new BusinessException(500, "小红书选题简报生成失败: " + e.getMessage());
        }
    }

    /* ==================== 封面策划 ==================== */

    public Map<String, Object> coverPlan(Long userId, XhsCoverPlanRequest req) {
        validate(req == null ? null : req.getTitle(), req == null ? null : req.getBody(), "标题或正文不能为空");
        Long taskId = deductAndTask(userId, FEATURE_COVER, "xhs_cover_plan", "小红书封面策划",
                "小红书", req.getTitle());
        try {
            StringBuilder user = new StringBuilder();
            user.append("标题：").append(safe(req.getTitle())).append("\n");
            user.append("正文：\n").append(safe(req.getBody())).append("\n");
            if (req.getScene() != null) {
                user.append("内容场景：").append(req.getScene()).append("\n");
            }
            if (req.getStyle() != null) {
                user.append("风格偏好：").append(req.getStyle()).append("\n");
            }
            user.append("请给出封面类型、主文案、副文案、构图、配色与可直接生图的英文 Prompt。");
            JSONObject json = parseObject(chat(COVER_SYSTEM, user.toString(), "小红书封面策划"));
            markTaskSuccess(taskId, coverPlanText(json));
            return json;
        } catch (BusinessException e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        } catch (Exception e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw new BusinessException(500, "小红书封面策划生成失败: " + e.getMessage());
        }
    }

    /* ==================== 置顶评论 ==================== */

    public Map<String, Object> pinnedComment(Long userId, XhsPinnedCommentRequest req) {
        validate(req == null ? null : req.getTitle(), req == null ? null : req.getBody(), "标题或正文不能为空");
        Long taskId = deductAndTask(userId, FEATURE_PINNED, "xhs_pinned_comment", "小红书置顶评论",
                "小红书", req.getTitle());
        try {
            StringBuilder user = new StringBuilder();
            user.append("标题：").append(safe(req.getTitle())).append("\n");
            user.append("正文：\n").append(safe(req.getBody())).append("\n");
            if (req.getScene() != null) {
                user.append("内容场景：").append(req.getScene()).append("\n");
            }
            if (req.getCity() != null) {
                user.append("城市/地点：").append(req.getCity()).append("\n");
            }
            JSONObject json = parseObject(chat(PINNED_SYSTEM, user.toString(), "小红书置顶评论"));
            markTaskSuccess(taskId, pinnedText(json));
            return json;
        } catch (BusinessException e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        } catch (Exception e) {
            genTaskService.markFailed(taskId, e.getMessage());
            throw new BusinessException(500, "小红书置顶评论生成失败: " + e.getMessage());
        }
    }

    /* ==================== 合并规则与大模型结果 ==================== */

    private XhsReviewResult mergeReview(XhsReviewResult rule, String content) {
        JSONObject json;
        try {
            json = parseObject(content);
        } catch (Exception e) {
            log.warn("小红书质检结果解析失败: {}", e.getMessage());
            return rule;
        }

        XhsReviewResult.TitleReview title = rule.getTitle();
        JSONObject titleJson = json.getJSONObject("title");
        if (titleJson != null) {
            List<XhsReviewResult.DimensionScore> dimensions = parseDimensions(titleJson.getJSONArray("dimensions"));
            if (dimensions.size() >= 5) {
                int sum = dimensions.stream().mapToInt(d -> d.getScore() == null ? 0 : d.getScore()).sum();
                title = XhsReviewResult.TitleReview.builder()
                        .score(Math.min(100, sum))
                        .length(title.getLength())
                        .dimensions(dimensions)
                        .issues(distinct(mergeList(title.getIssues(), toStringList(titleJson.getJSONArray("issues")))))
                        .rewrites(toStringList(titleJson.getJSONArray("rewrites")))
                        .build();
            } else {
                title.setIssues(distinct(mergeList(title.getIssues(), toStringList(titleJson.getJSONArray("issues")))));
                title.setRewrites(toStringList(titleJson.getJSONArray("rewrites")));
            }
        }

        XhsReviewResult.HumanizeReview humanize = rule.getHumanize();
        JSONObject humanizeJson = json.getJSONObject("humanize");
        if (humanizeJson != null) {
            Integer score = humanizeJson.getInt("score");
            humanize = XhsReviewResult.HumanizeReview.builder()
                    .score(score != null && score >= 0 && score <= 100 ? score : humanize.getScore())
                    .issues(distinct(mergeList(humanize.getIssues(),
                            toStringList(humanizeJson.getJSONArray("issues")))))
                    .build();
        }

        XhsReviewResult.QualityReview quality = rule.getQuality();
        JSONObject qualityJson = json.getJSONObject("quality");
        if (qualityJson != null) {
            Integer ces = qualityJson.getInt("ces");
            String formatType = qualityJson.getStr("formatType");
            if (formatType == null || formatType.isBlank()) {
                formatType = quality.getFormatType();
            }
            mergeChecklistTips(quality.getChecklist(), qualityJson.getJSONArray("checklist"));
            quality = XhsReviewResult.QualityReview.builder()
                    .passed(quality.getPassed())
                    .total(quality.getTotal())
                    .checklist(quality.getChecklist())
                    .ces(ces != null && ces > 0 ? ces : quality.getCes())
                    .formatType(formatType)
                    .build();
        }

        // 合规以规则引擎为权威，大模型只做补充
        XhsReviewResult.ComplianceReview compliance = rule.getCompliance();
        JSONObject complianceJson = json.getJSONObject("compliance");
        if (complianceJson != null) {
            List<XhsReviewResult.Hit> hits = new ArrayList<>(compliance.getHits());
            List<XhsReviewResult.Hit> llmHits = parseHits(complianceJson.getJSONArray("hits"));
            for (XhsReviewResult.Hit hit : llmHits) {
                boolean exists = hits.stream().anyMatch(h -> h.getWord() != null && h.getWord().equals(hit.getWord()));
                if (!exists) {
                    hits.add(hit);
                }
            }
            boolean blocked = Boolean.TRUE.equals(compliance.getBlocked())
                    || Boolean.TRUE.equals(complianceJson.getBool("blocked"));
            compliance = XhsReviewResult.ComplianceReview.builder()
                    .blocked(blocked)
                    .level(blocked ? "block" : (hits.isEmpty() ? "pass" : "warn"))
                    .hits(hits)
                    .safeCtas(compliance.getSafeCtas())
                    .build();
        }

        List<String> suggestions = distinct(mergeList(rule.getSuggestions(),
                toStringList(json.getJSONArray("suggestions"))));
        String summary = json.getStr("summary");
        if (Boolean.TRUE.equals(compliance.getBlocked())) {
            summary = rule.getSummary();
        } else if (summary == null || summary.isBlank()) {
            summary = rule.getSummary();
        }

        int qualityPct = quality.getTotal() == 0 ? 0 : quality.getPassed() * 100 / quality.getTotal();
        int complianceScore = Boolean.TRUE.equals(compliance.getBlocked()) ? 0
                : (compliance.getHits().isEmpty() ? 100 : 80);
        int overall = (int) Math.round(title.getScore() * 0.4 + qualityPct * 0.3
                + humanize.getScore() * 0.2 + complianceScore * 0.1);
        if (Boolean.TRUE.equals(compliance.getBlocked())) {
            overall = Math.min(overall, 59);
        }

        return XhsReviewResult.builder()
                .overallScore(Math.max(0, Math.min(100, overall)))
                .blocked(compliance.getBlocked())
                .summary(summary)
                .title(title)
                .compliance(compliance)
                .humanize(humanize)
                .quality(quality)
                .tag(rule.getTag())
                .suggestions(suggestions.size() > 10 ? new ArrayList<>(suggestions.subList(0, 10)) : suggestions)
                .highlights(rule.getHighlights())
                .build();
    }

    private List<XhsReviewResult.DimensionScore> parseDimensions(JSONArray array) {
        List<XhsReviewResult.DimensionScore> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (Object obj : array) {
            JSONObject item = JSONUtil.parseObj(obj);
            Integer score = item.getInt("score");
            list.add(XhsReviewResult.DimensionScore.builder()
                    .name(item.getStr("name", "维度"))
                    .score(score == null ? 0 : Math.max(0, Math.min(20, score)))
                    .max(20)
                    .comment(item.getStr("comment", ""))
                    .build());
        }
        return list;
    }

    private void mergeChecklistTips(List<XhsReviewResult.CheckItem> checklist, JSONArray array) {
        if (array == null || checklist == null) {
            return;
        }
        for (Object obj : array) {
            JSONObject item = JSONUtil.parseObj(obj);
            String name = item.getStr("name", "");
            String tip = item.getStr("tip", "");
            for (XhsReviewResult.CheckItem c : checklist) {
                if (c.getName().equals(name) && !tip.isBlank()) {
                    c.setTip(tip);
                }
            }
        }
    }

    private List<XhsReviewResult.Hit> parseHits(JSONArray array) {
        List<XhsReviewResult.Hit> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (Object obj : array) {
            JSONObject item = JSONUtil.parseObj(obj);
            String word = item.getStr("word", "");
            if (word.isBlank()) {
                continue;
            }
            list.add(XhsReviewResult.Hit.builder()
                    .word(word)
                    .type(item.getStr("type", "其他"))
                    .suggestion(item.getStr("suggestion", "删除或改写该表述"))
                    .build());
        }
        return list;
    }

    private String buildReviewUser(XhsReviewRequest req) {
        StringBuilder user = new StringBuilder();
        user.append("标题：").append(safe(req.getTitle())).append("\n");
        user.append("正文：\n").append(safe(req.getBody())).append("\n");
        if (req.getTags() != null && !req.getTags().isEmpty()) {
            user.append("标签：").append(String.join("、", req.getTags())).append("\n");
        }
        if (req.getScene() != null) {
            user.append("内容场景：").append(req.getScene()).append("\n");
        }
        if (req.getKeyword() != null) {
            user.append("核心搜索词：").append(req.getKeyword()).append("\n");
        }
        user.append("请按系统要求输出质检 JSON。");
        return user.toString();
    }

    private Long deductAndTask(Long userId, String featureCode, String taskType, String description,
                               String platform, String brand) {
        if (!featurePointsService.isFeatureEnabled(featureCode)) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        int cost = featurePointsService.getCost(featureCode);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, MODEL, description, MODULE);
        }
        return genTaskService.createTask(userId, MODULE, taskType, featureCode, description, platform, brand);
    }

    /**
     * 任务成功时落一份可读文本，任务历史打开后能看到本次生成的具体内容，而不是空记录。
     */
    private void markTaskSuccess(Long taskId, String content) {
        genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
    }

    private String reviewText(XhsReviewResult result) {
        if (result == null) {
            return "小红书发布前质检已完成";
        }
        StringBuilder sb = new StringBuilder("## 小红书发布前质检\n\n");
        sb.append("- 综合得分：")
                .append(result.getOverallScore() == null ? 0 : result.getOverallScore())
                .append("/100\n");
        sb.append("- 是否拦截：").append(Boolean.TRUE.equals(result.getBlocked()) ? "是" : "否").append("\n");
        if (result.getSummary() != null && !result.getSummary().isBlank()) {
            sb.append("- 结论：").append(result.getSummary()).append("\n");
        }
        XhsReviewResult.ComplianceReview compliance = result.getCompliance();
        if (compliance != null && compliance.getHits() != null && !compliance.getHits().isEmpty()) {
            sb.append("\n### 风险表述\n");
            for (XhsReviewResult.Hit hit : compliance.getHits()) {
                sb.append("- ").append(safe(hit.getWord()));
                if (hit.getType() != null && !hit.getType().isBlank()) {
                    sb.append("（").append(hit.getType()).append("）");
                }
                if (hit.getSuggestion() != null && !hit.getSuggestion().isBlank()) {
                    sb.append("：").append(hit.getSuggestion());
                }
                sb.append("\n");
            }
        }
        if (result.getSuggestions() != null && !result.getSuggestions().isEmpty()) {
            sb.append("\n### 优化建议\n");
            for (String suggestion : result.getSuggestions()) {
                sb.append("- ").append(suggestion).append("\n");
            }
        }
        return sb.toString().trim();
    }

    private String rewriteText(String title, String body, List<String> tags, List<String> changes) {
        StringBuilder sb = new StringBuilder("## 小红书内容改写\n\n");
        sb.append("### 标题\n").append(safe(title)).append("\n\n");
        sb.append("### 正文\n").append(safe(body)).append("\n\n");
        if (tags != null && !tags.isEmpty()) {
            sb.append("### 标签\n");
            for (String tag : tags) {
                sb.append('#').append(tag).append(' ');
            }
            sb.append("\n\n");
        }
        if (changes != null && !changes.isEmpty()) {
            sb.append("### 修改说明\n");
            for (String change : changes) {
                sb.append("- ").append(change).append("\n");
            }
        }
        return sb.toString().trim();
    }

    private String topicPlanText(JSONObject json) {
        StringBuilder sb = new StringBuilder("## 小红书选题简报\n\n");
        JSONObject brief = json.getJSONObject("brief");
        if (brief != null) {
            appendField(sb, "核心问题", brief.getStr("coreQuestion"));
            appendField(sb, "目标读者", brief.getStr("targetAudience"));
            appendField(sb, "主关键词", brief.getStr("mainKeyword"));
            appendField(sb, "辅助关键词", joinArray(brief.getJSONArray("auxKeywords")));
            appendField(sb, "硬信息点", joinArray(brief.getJSONArray("hardInfoPoints")));
            appendField(sb, "情绪转折", brief.getStr("emotionTurn"));
            appendField(sb, "素材需求", joinArray(brief.getJSONArray("materialNeeds")));
            appendField(sb, "差异化", brief.getStr("differentiation"));
        }
        JSONArray topics = json.getJSONArray("topics");
        if (topics != null && !topics.isEmpty()) {
            sb.append("\n### 选题方向\n");
            int index = 1;
            for (Object item : topics) {
                JSONObject topic = JSONUtil.parseObj(item);
                sb.append(index++).append(". ").append(safe(topic.getStr("title")));
                String format = topic.getStr("format");
                if (format != null && !format.isBlank()) {
                    sb.append("（").append(format).append("）");
                }
                sb.append("\n");
                appendSubField(sb, "角度", topic.getStr("angle"));
                appendSubField(sb, "理由", topic.getStr("why"));
            }
        }
        JSONArray matrix = json.getJSONArray("matrix");
        if (matrix != null && !matrix.isEmpty()) {
            sb.append("\n### 10 天选题矩阵\n");
            for (Object item : matrix) {
                JSONObject row = JSONUtil.parseObj(item);
                sb.append("- ").append(safe(row.getStr("day")))
                        .append("｜").append(safe(row.getStr("type")))
                        .append("｜").append(safe(row.getStr("topic")))
                        .append("\n");
            }
        }
        return sb.toString().trim();
    }

    private String coverPlanText(JSONObject json) {
        StringBuilder sb = new StringBuilder("## 小红书封面策划\n\n");
        appendField(sb, "封面类型", json.getStr("coverType"));
        appendField(sb, "主文案", json.getStr("mainText"));
        appendField(sb, "副文案", json.getStr("subText"));
        appendField(sb, "构图", json.getStr("composition"));
        appendField(sb, "配色", json.getStr("colors"));
        appendField(sb, "生图 Prompt", json.getStr("imagePrompt"));
        appendTips(sb, json.getJSONArray("tips"));
        return sb.toString().trim();
    }

    private String pinnedText(JSONObject json) {
        StringBuilder sb = new StringBuilder("## 小红书置顶评论\n\n");
        sb.append(safe(json.getStr("comment"))).append("\n");
        appendTips(sb, json.getJSONArray("tips"));
        return sb.toString().trim();
    }

    private void appendField(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("- ").append(label).append("：").append(value).append("\n");
        }
    }

    private void appendSubField(StringBuilder sb, String label, String value) {
        if (value != null && !value.isBlank()) {
            sb.append("  - ").append(label).append("：").append(value).append("\n");
        }
    }

    private void appendTips(StringBuilder sb, JSONArray tips) {
        if (tips == null || tips.isEmpty()) {
            return;
        }
        sb.append("\n### 提示\n");
        for (Object tip : tips) {
            sb.append("- ").append(String.valueOf(tip)).append("\n");
        }
    }

    private String joinArray(JSONArray array) {
        if (array == null || array.isEmpty()) {
            return null;
        }
        List<String> values = new ArrayList<>();
        for (Object item : array) {
            if (item != null) {
                values.add(String.valueOf(item));
            }
        }
        return values.isEmpty() ? null : String.join("、", values);
    }

    private String chat(String system, String user, String action) {
        try {
            return cleanJson(deepSeekClient.chatFlash(system, user));
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    private JSONObject parseObject(String content) {
        String json = cleanJson(content);
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        return JSONUtil.parseObj(json);
    }

    private String cleanJson(String content) {
        if (content == null) {
            return "";
        }
        String text = content.trim();
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline > 0) {
                text = text.substring(firstNewline + 1);
            }
            int fence = text.lastIndexOf("```");
            if (fence > 0) {
                text = text.substring(0, fence);
            }
        }
        return text.trim();
    }

    private String ensureTitle(String title) {
        String value = title == null ? "" : title.trim();
        if (ruleEngine.countChars(value) <= 20) {
            return value;
        }
        return ruleEngine.takeChars(value, 19) + "…";
    }

    private List<String> normalizeTags(JSONArray array) {
        List<String> result = toStringList(array);
        List<String> tags = new ArrayList<>();
        for (String t : result) {
            String v = t.replace("#", "").trim();
            if (!v.isEmpty() && !tags.contains(v)) {
                tags.add(v);
            }
        }
        if (tags.size() > 10) {
            return new ArrayList<>(tags.subList(0, 10));
        }
        return tags;
    }

    private List<String> toStringList(JSONArray array) {
        List<String> list = new ArrayList<>();
        if (array == null) {
            return list;
        }
        for (Object obj : array) {
            if (obj != null) {
                String v = String.valueOf(obj).trim();
                if (!v.isEmpty()) {
                    list.add(v);
                }
            }
        }
        return list;
    }

    private List<String> mergeList(List<String> a, List<String> b) {
        List<String> result = new ArrayList<>();
        if (a != null) {
            result.addAll(a);
        }
        if (b != null) {
            result.addAll(b);
        }
        return result;
    }

    private List<String> distinct(List<String> list) {
        return new ArrayList<>(new LinkedHashSet<>(list));
    }

    private String safe(String text) {
        return text == null ? "" : text;
    }

    private void validate(String a, String b, String message) {
        boolean aBlank = a == null || a.isBlank();
        boolean bBlank = b == null || b.isBlank();
        if (aBlank && bBlank) {
            throw new BusinessException(400, message);
        }
        if (a != null && a.length() > 20000) {
            throw new BusinessException(400, "输入内容过长");
        }
        if (b != null && b.length() > 20000) {
            throw new BusinessException(400, "输入内容过长");
        }
    }
}
