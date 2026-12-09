package com.marketing.generator.service;

import com.marketing.generator.dto.XhsReviewRequest;
import com.marketing.generator.dto.XhsReviewResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 小红书发布前规则检测引擎。
 * <p>
 * 只做可解释、零成本的确定性检查：标题字数、搜索词前置、CTA 黑名单、
 * 极限词/医疗功效/导流/迷信、AI 高频词、emoji 密度、标签数量等。
 * 语义评分与改写建议由 {@link XhsContentService} 调用大模型补充。
 */
@Component
public class XhsRuleEngine {

    private static final int TITLE_LIMIT = 20;
    private static final int TAG_MIN = 6;
    private static final int TAG_MAX = 10;

    private static final List<String> SAFE_CTAS = List.of(
            "你怎么看？评论区聊聊",
            "你有什么经验？一起交流",
            "你觉得哪个方法更适合你？",
            "收藏备用，下次直接用",
            "欢迎在评论区分享你的做法",
            "这个问题你怎么解决的？"
    );

    private static final List<String> WASTE_WORDS = List.of(
            "干货", "实录", "指南", "一则", "纯干货", "来了", "必看", "揭秘",
            "天花板", "封神", "bestseller"
    );

    private static final List<String> PAIN_WORDS = List.of(
            "没人看", "没流量", "没客人", "不会", "踩坑", "后悔", "焦虑", "贵",
            "难", "卡在", "翻车", "白花钱", "做错", "选错", "失败", "头痛", "麻烦"
    );

    private static final List<String> EMOTION_WORDS = List.of(
            "谁懂", "救命", "居然", "竟然", "结果", "其实", "劝退", "别买", "后悔",
            "啊啊", "绝了", "离谱", "没想到", "打脸", "反转", "吐槽", "自嘲"
    );

    private static final List<String> BENEFIT_WORDS = List.of(
            "省", "赚", "变", "学会", "搞定", "避坑", "推荐", "方法", "清单", "攻略",
            "步骤", "技巧", "提升", "改善", "解决", "搞定", "不再", "告别"
    );

    private static final List<String> SURPRISE_WORDS = List.of(
            "没想到", "结果", "居然", "竟然", "反而", "其实", "踩坑", "翻车",
            "意外", "打脸", "离谱", "出乎意料"
    );

    private static final List<String> HOOK_MARKERS = List.of(
            "去年", "今年", "上周", "昨天", "今天", "早上", "晚上", "凌晨", "周末",
            "分钟", "小时", "个月", "元", "块", "岁", "天", "第一次", "上次"
    );

    private static final List<String> AI_FLAVOR_WORDS = List.of(
            "首先", "其次", "最后", "值得注意的是", "值得一提的是", "总而言之",
            "总的来说", "综上所述", "然而", "此外", "不仅", "而且", "赋能",
            "闭环", "抓手", "底层逻辑", "打法", "维度", "综上所述"
    );

    private static final Map<String, List<String>> COMPLIANCE_RULES = new LinkedHashMap<>();

    static {
        COMPLIANCE_RULES.put("诱导互动", List.of(
                "免费", "白嫖", "0元", "不花钱", "送你", "送你一份", "评论送", "评论抽",
                "评论领", "扣1领取", "私信送", "有惊喜", "解锁", "彩蛋", "隐藏福利",
                "不看后悔", "评论区发", "评论区扣", "评论区告诉我", "私信我"
        ));
        COMPLIANCE_RULES.put("站外导流", List.of(
                "微信", "加V", "加v", "扣我", "主页链接", "淘宝", "天猫", "京东",
                "二维码", "公众号", "抖音搜索", "同名抖音"
        ));
        COMPLIANCE_RULES.put("极限词", List.of(
                "顶级", "国家级", "100%", "百分百", "销量冠军", "永久", "唯一", "绝对",
                "最好", "最佳", "最强", "最便宜", "最低价", "最高级", "最先进",
                "第一品牌", "全国第一", "全球第一", "销量第一", "必买", "闭眼入"
        ));
        COMPLIANCE_RULES.put("医疗功效", List.of(
                "祛痘", "美白", "淡斑", "瘦身", "生发", "抗敏", "修复屏障",
                "7天见效", "治疗", "疗效", "药到病除", "根治"
        ));
        COMPLIANCE_RULES.put("迷信玄学", List.of(
                "转运", "旺财", "算命", "开光", "接好运", "去霉运", "祈福", "许愿",
                "保佑", "转发有好运"
        ));
        COMPLIANCE_RULES.put("种草夸大", List.of(
                "绝绝子", "yyds", "YYDS", "必入", "封神", "天花板", "无敌", "神器"
        ));
    }

    private static final Set<String> BLOCK_TYPES = Set.of(
            "诱导互动", "站外导流", "极限词", "医疗功效", "迷信玄学"
    );

    private static final Pattern CTA_PATTERN = Pattern.compile(
            "帮你.{0,4}(看|诊断|分析|评估|优化|做)|(点赞|收藏|关注).{0,6}(有惊喜|解锁|送|抽|领)|(私信|评论).{0,4}(领取|送|抽)");
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern EMOJI_PATTERN = Pattern.compile(
            "[\\uD800-\\uDBFF][\\uDC00-\\uDFFF]|[\\u2600-\\u27BF]");
    private static final Pattern TAG_PATTERN = Pattern.compile("#([A-Za-z0-9_\\u4e00-\\u9fa5]+)");
    private static final Pattern LIST_PATTERN = Pattern.compile("(?m)^\\s*\\d+[.、]");

    /**
     * 纯规则质检，作为大模型评分失败时的兜底，也作为客观红线判定依据。
     */
    public XhsReviewResult review(XhsReviewRequest req) {
        String title = safe(req == null ? null : req.getTitle());
        String body = safe(req == null ? null : req.getBody());
        List<String> tags = req == null || req.getTags() == null ? List.of() : req.getTags();

        XhsReviewResult.TitleReview titleReview = scoreTitle(title, safe(req == null ? null : req.getKeyword()));
        XhsReviewResult.ComplianceReview compliance = checkCompliance(title + "\n" + body + "\n" + String.join(" ", tags));
        XhsReviewResult.HumanizeReview humanize = checkHumanize(title, body);
        XhsReviewResult.QualityReview quality = checkQuality(title, body);
        XhsReviewResult.TagReview tagReview = checkTags(body, tags);

        List<String> suggestions = new ArrayList<>();
        suggestions.addAll(titleReview.getIssues());
        for (XhsReviewResult.CheckItem item : quality.getChecklist()) {
            if (Boolean.FALSE.equals(item.getPassed()) && item.getTip() != null) {
                suggestions.add(item.getTip());
            }
        }
        suggestions.addAll(humanize.getIssues());
        for (XhsReviewResult.Hit hit : compliance.getHits()) {
            suggestions.add(hit.getSuggestion());
        }
        if (tagReview.getAdvice() != null) {
            suggestions.add(tagReview.getAdvice());
        }

        List<String> highlights = new ArrayList<>();
        if (titleReview.getLength() != null && titleReview.getLength() <= TITLE_LIMIT) {
            highlights.add("标题长度合规");
        }
        if (titleReview.getDimensions() != null) {
            for (XhsReviewResult.DimensionScore d : titleReview.getDimensions()) {
                if ("搜索词前置".equals(d.getName()) && d.getScore() != null && d.getScore() >= 16) {
                    highlights.add("核心搜索词靠前");
                }
            }
        }
        if (quality.getChecklist() != null) {
            for (XhsReviewResult.CheckItem item : quality.getChecklist()) {
                if ("正文硬信息≥3".equals(item.getName()) && Boolean.TRUE.equals(item.getPassed())) {
                    highlights.add("正文硬信息充足");
                }
                if ("前40字是具体场景".equals(item.getName()) && Boolean.TRUE.equals(item.getPassed())) {
                    highlights.add("开头有具体钩子");
                }
            }
        }
        if (Boolean.TRUE.equals(compliance.getBlocked()) == false && compliance.getHits().isEmpty()) {
            highlights.add("未命中平台红线");
        }

        int qualityPct = quality.getTotal() == 0 ? 0 : quality.getPassed() * 100 / quality.getTotal();
        int complianceScore = Boolean.TRUE.equals(compliance.getBlocked()) ? 0
                : (compliance.getHits().isEmpty() ? 100 : 80);
        int overall = (int) Math.round(
                titleReview.getScore() * 0.4 + qualityPct * 0.3 + humanize.getScore() * 0.2 + complianceScore * 0.1);
        if (Boolean.TRUE.equals(compliance.getBlocked())) {
            overall = Math.min(overall, 59);
        }
        overall = clamp(overall, 0, 100);

        return XhsReviewResult.builder()
                .overallScore(overall)
                .blocked(compliance.getBlocked())
                .summary(buildSummary(overall, compliance.getBlocked()))
                .title(titleReview)
                .compliance(compliance)
                .humanize(humanize)
                .quality(quality)
                .tag(tagReview)
                .suggestions(limit(distinct(suggestions), 10))
                .highlights(limit(distinct(highlights), 6))
                .build();
    }

    public XhsReviewResult.TitleReview scoreTitle(String title, String keyword) {
        int length = countChars(title);
        List<String> issues = new ArrayList<>();
        if (length == 0) {
            issues.add("标题为空，建议先写一个 20 字以内的具体标题");
        } else if (length > TITLE_LIMIT) {
            issues.add("标题 " + length + " 字，超过 20 字，信息流会被折叠");
        }
        boolean waste = containsAny(title, WASTE_WORDS);
        if (waste) {
            issues.add("标题含无搜索价值的废词（如干货/指南/必看），建议删掉");
        }

        int semantic = length == 0 ? 0 : (length <= TITLE_LIMIT ? 18 : (length <= 26 ? 12 : 6));
        if (waste) {
            semantic -= 4;
        }
        int pain = containsAny(title, PAIN_WORDS) || hasDigit(title) ? 18 : 11;
        int search;
        if (isBlank(keyword)) {
            search = length == 0 ? 0 : 12;
            issues.add("未提供核心搜索词，建议补充后验证标题前置词");
        } else {
            String head = takeChars(title, 10);
            if (head.contains(keyword)) {
                search = 20;
            } else if (title.contains(keyword)) {
                search = 14;
                issues.add("核心搜索词「" + keyword + "」未出现在标题前 10 字");
            } else {
                search = 8;
                issues.add("标题未包含核心搜索词「" + keyword + "」");
            }
        }
        int emotion = hasDigit(title) || containsAny(title, EMOTION_WORDS) || hasQuestionOrExclaim(title) ? 18 : 11;
        int benefit = containsAny(title, BENEFIT_WORDS) ? 18 : 10;

        List<XhsReviewResult.DimensionScore> dimensions = List.of(
                dimension("语义清晰度", semantic, "一眼看懂这篇讲什么"),
                dimension("痛点关联", pain, "是否直接命中目标读者的焦虑或渴望"),
                dimension("搜索词前置", search, "核心搜索词是否在标题前 10 字"),
                dimension("情绪钩子", emotion, "是否有数字反差/反常识/情绪词"),
                dimension("利益承诺", benefit, "看完是否知道能得到什么")
        );
        int score = clamp(semantic, 0, 20) + clamp(pain, 0, 20) + clamp(search, 0, 20)
                + clamp(emotion, 0, 20) + clamp(benefit, 0, 20);

        return XhsReviewResult.TitleReview.builder()
                .score(score)
                .length(length)
                .dimensions(dimensions)
                .issues(issues)
                .rewrites(new ArrayList<>())
                .build();
    }

    public XhsReviewResult.ComplianceReview checkCompliance(String text) {
        List<XhsReviewResult.Hit> hits = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Map.Entry<String, List<String>> entry : COMPLIANCE_RULES.entrySet()) {
            String type = entry.getKey();
            for (String word : entry.getValue()) {
                if (text.contains(word) && seen.add(type + ":" + word)) {
                    hits.add(XhsReviewResult.Hit.builder()
                            .word(word)
                            .type(type)
                            .suggestion(suggestionOf(type))
                            .build());
                }
            }
        }
        Matcher cta = CTA_PATTERN.matcher(text);
        while (cta.find() && seen.add("诱导互动:" + cta.group())) {
            hits.add(XhsReviewResult.Hit.builder()
                    .word(cta.group())
                    .type("诱导互动")
                    .suggestion(suggestionOf("诱导互动"))
                    .build());
        }
        boolean blocked = hits.stream().anyMatch(h -> BLOCK_TYPES.contains(h.getType()));
        String level = blocked ? "block" : (hits.isEmpty() ? "pass" : "warn");
        return XhsReviewResult.ComplianceReview.builder()
                .blocked(blocked)
                .level(level)
                .hits(hits)
                .safeCtas(SAFE_CTAS)
                .build();
    }

    public XhsReviewResult.HumanizeReview checkHumanize(String title, String body) {
        String text = title + "\n" + body;
        List<String> issues = new ArrayList<>();
        Set<String> found = new LinkedHashSet<>();
        for (String word : AI_FLAVOR_WORDS) {
            if (text.contains(word)) {
                found.add(word);
            }
        }
        if (!found.isEmpty()) {
            issues.add("出现 AI 高频表达：" + String.join("、", limit(new ArrayList<>(found), 5)) + "，建议改成口语化表达");
        }
        int emojiCount = countEmoji(text);
        if (emojiCount > 6) {
            issues.add("emoji 共 " + emojiCount + " 个，建议每段最多 1 个，避免堆叠");
        }
        List<String> paragraphs = paragraphs(body);
        if (paragraphs.size() >= 2) {
            long longParas = paragraphs.stream().filter(p -> p.length() > 100).count();
            if (longParas == paragraphs.size()) {
                issues.add("段落都偏长，建议穿插 1-2 句的短段，制造呼吸感");
            }
        }
        int score = 100 - found.size() * 10 - (emojiCount > 6 ? 10 : 0)
                - (paragraphs.size() >= 2 && paragraphs.stream().allMatch(p -> p.length() > 100) ? 10 : 0);
        return XhsReviewResult.HumanizeReview.builder()
                .score(clamp(score, 0, 100))
                .issues(issues)
                .build();
    }

    public XhsReviewResult.QualityReview checkQuality(String title, String body) {
        String first40 = takeChars(safe(body), 40);
        boolean hook = hasDigit(first40) || containsAny(first40, HOOK_MARKERS);
        boolean firstPerson = body.contains("我");
        boolean surprise = containsAny(body, SURPRISE_WORDS);
        int bodyLen = body.length();
        boolean lengthOk = bodyLen >= 150 && bodyLen <= 2000;
        int hardInfo = countNumbers(body);
        boolean enoughInfo = hardInfo >= 3;
        boolean paragraphsOk = paragraphs(body).size() >= 3;
        String tail = takeLastChars(body, 100);
        boolean ctaQuestion = tail.contains("?") || tail.contains("？") || tail.contains("你")
                || tail.contains("哪") || tail.contains("怎么");
        boolean valueWithoutCta = bodyLen >= 100;

        List<XhsReviewResult.CheckItem> checklist = new ArrayList<>();
        checklist.add(item("前40字是具体场景", hook, "前 40 字用具体时间/人物/数字/场景开头，不要背景铺垫"));
        checklist.add(item("第一人称叙事", firstPerson, "多用「我」讲自己的经历，少用教学腔的「你」"));
        checklist.add(item("有意外或踩坑", surprise, "加入一处反转、踩坑或出乎意料的数据，增加人味"));
        checklist.add(item("正文字数合适", lengthOk, "正文建议 550-650 字，至少 150 字，最多 2000 字"));
        checklist.add(item("正文硬信息≥3", enoughInfo, "补充具体价格/时间/步骤/数字等硬信息（至少 3 处）"));
        checklist.add(item("段落节奏", paragraphsOk, "至少 3 个自然段，长短句混合，用空行断句"));
        checklist.add(item("CTA 是开放提问", ctaQuestion, "结尾改成开放讨论式提问，不要喊「点赞收藏关注」"));
        checklist.add(item("去掉 CTA 仍有价值", valueWithoutCta, "正文去掉引导语后仍要给读者可带走的信息"));

        int passed = (int) checklist.stream().filter(c -> Boolean.TRUE.equals(c.getPassed())).count();
        String formatType = detectFormat(body);
        int ces = estimateCes(formatType, hook, surprise, ctaQuestion, hardInfo);

        return XhsReviewResult.QualityReview.builder()
                .passed(passed)
                .total(checklist.size())
                .checklist(checklist)
                .ces(ces)
                .formatType(formatType)
                .build();
    }

    public XhsReviewResult.TagReview checkTags(String body, List<String> tags) {
        List<String> actual = new ArrayList<>();
        if (tags != null) {
            for (String t : tags) {
                String v = safe(t).replace("#", "").trim();
                if (!v.isEmpty() && !actual.contains(v)) {
                    actual.add(v);
                }
            }
        }
        if (actual.isEmpty()) {
            Matcher m = TAG_PATTERN.matcher(safe(body));
            while (m.find()) {
                String v = m.group(1);
                if (!actual.contains(v)) {
                    actual.add(v);
                }
            }
        }
        boolean hasAiLabel = actual.stream().anyMatch(t -> t.contains("AI辅助创作"))
                || safe(body).contains("AI辅助创作");
        boolean passed = actual.size() >= 1 && actual.size() <= TAG_MAX;
        String advice;
        if (actual.isEmpty()) {
            advice = "建议补充 6-10 个标签：2-5 个垂类词 + 3 个泛流量词 + 1-2 个长尾词";
        } else if (actual.size() < TAG_MIN) {
            advice = "当前 " + actual.size() + " 个标签，建议补到 6-10 个，覆盖垂类词与搜索长尾词";
        } else if (actual.size() > TAG_MAX) {
            advice = "当前 " + actual.size() + " 个标签，超过 10 个会被平台截断";
        } else {
            advice = "标签数量合适，注意与标题、正文首段共用同一批核心关键词";
        }
        if (!hasAiLabel) {
            advice = advice + "；AI 参与创作建议加上 #AI辅助创作";
        }
        return XhsReviewResult.TagReview.builder()
                .count(actual.size())
                .passed(passed)
                .advice(advice)
                .hasAiLabel(hasAiLabel)
                .build();
    }

    /* ==================== 工具方法 ==================== */

    public int countChars(String text) {
        String v = safe(text).replace("\uFE0F", "").replace("\u200D", "");
        return v.codePointCount(0, v.length());
    }

    public String takeChars(String text, int n) {
        String v = safe(text);
        if (v.isEmpty() || n <= 0) {
            return "";
        }
        int count = v.codePointCount(0, v.length());
        if (count <= n) {
            return v;
        }
        return v.substring(0, v.offsetByCodePoints(0, n));
    }

    public int countNumbers(String text) {
        Matcher m = NUMBER_PATTERN.matcher(safe(text));
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }

    private int countEmoji(String text) {
        Matcher m = EMOJI_PATTERN.matcher(safe(text));
        int count = 0;
        while (m.find()) {
            count++;
        }
        return count;
    }

    private List<String> paragraphs(String text) {
        List<String> result = new ArrayList<>();
        for (String line : safe(text).split("\\n")) {
            String v = line.trim();
            if (!v.isEmpty()) {
                result.add(v);
            }
        }
        return result;
    }

    private String detectFormat(String body) {
        String v = safe(body);
        if (v.length() <= 80) {
            return "短吐槽型";
        }
        if (LIST_PATTERN.matcher(v).find()) {
            return "半干货型";
        }
        return "叙述型";
    }

    private int estimateCes(String formatType, boolean hook, boolean surprise, boolean cta, int hardInfo) {
        int base;
        if ("短吐槽型".equals(formatType)) {
            base = 15;
        } else if ("半干货型".equals(formatType)) {
            base = 22;
        } else {
            base = 40;
        }
        int score = base + Math.min(hardInfo, 6) * 3 + (hook ? 5 : 0) + (surprise ? 5 : 0) + (cta ? 3 : 0);
        return clamp(score, 0, 100);
    }

    private String buildSummary(int score, Boolean blocked) {
        if (Boolean.TRUE.equals(blocked)) {
            return "命中平台红线，建议按提示修改后再发布";
        }
        if (score >= 80) {
            return "整体质量不错，修改细节后可以发布";
        }
        if (score >= 60) {
            return "基础可用，建议优先优化标题与正文钩子";
        }
        return "内容质量偏低，建议按建议重写后再发布";
    }

    private String suggestionOf(String type) {
        switch (type) {
            case "诱导互动":
                return "删除诱导互动话术，改为开放讨论式 CTA，如「你怎么看？评论区聊聊」";
            case "站外导流":
                return "删除站外导流信息，联系方式只走平台官方私信";
            case "极限词":
                return "极限词改为客观描述，如「口碑不错」「很多人回购」";
            case "医疗功效":
                return "只描述使用感受，不承诺疗效，删除功效性宣称";
            case "迷信玄学":
                return "删除迷信/玄学话术，避免平台限流";
            default:
                return "种草夸大字眼改为客观体验描述，降低软限流风险";
        }
    }

    private XhsReviewResult.DimensionScore dimension(String name, int score, String comment) {
        return XhsReviewResult.DimensionScore.builder()
                .name(name)
                .score(clamp(score, 0, 20))
                .max(20)
                .comment(comment)
                .build();
    }

    private XhsReviewResult.CheckItem item(String name, boolean passed, String tip) {
        return XhsReviewResult.CheckItem.builder()
                .name(name)
                .passed(passed)
                .tip(passed ? "已通过" : tip)
                .build();
    }

    private boolean containsAny(String text, List<String> words) {
        String v = safe(text);
        for (String word : words) {
            if (v.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasDigit(String text) {
        return NUMBER_PATTERN.matcher(safe(text)).find();
    }

    private boolean hasQuestionOrExclaim(String text) {
        return safe(text).contains("?") || safe(text).contains("？")
                || safe(text).contains("!") || safe(text).contains("！");
    }

    private String takeLastChars(String text, int n) {
        String v = safe(text);
        int count = v.codePointCount(0, v.length());
        if (count <= n) {
            return v;
        }
        return v.substring(v.offsetByCodePoints(0, count - n));
    }

    private List<String> distinct(List<String> list) {
        return new ArrayList<>(new LinkedHashSet<>(list));
    }

    private List<String> limit(List<String> list, int max) {
        if (list.size() <= max) {
            return list;
        }
        return new ArrayList<>(list.subList(0, max));
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String safe(String text) {
        return text == null ? "" : text;
    }

    private boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
