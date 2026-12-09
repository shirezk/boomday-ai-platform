package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.WechatArticleBriefRequest;
import com.marketing.generator.dto.WechatArticleReviewRequest;
import com.marketing.generator.dto.WechatArticleWriteRequest;
import com.marketing.generator.integration.DeepSeekClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 公众号推文工作台：选题简报、正文写作、发布前质检与去 AI 味。
 * <p>
 * 提示词内置公众号内容方法论：先定「谁在说话」，再按 10 类品类方法策划与写作，
 * 全流程强调具体事实、图文穿插、重点句强调与去 AI 味。
 */
@Slf4j
@Service
public class WechatArticleService {

    private static final String MODULE = "wechat_article";
    private static final String PLATFORM = "微信公众号";

    private static final String FEATURE_BRIEF = "wechat_article_brief";
    private static final String FEATURE_WRITE = "wechat_article_write";
    private static final String FEATURE_REVIEW = "wechat_article_review";

    private static final Set<String> CATEGORIES = Set.of(
            "科技数码", "资讯政务", "文化情感", "财经财富", "知识科普",
            "时尚生活", "美食旅行", "人物特稿", "影视剧评", "活动营销");

    private static final Map<String, String> CATEGORY_GUIDES = new HashMap<>();

    static {
        CATEGORY_GUIDES.put("科技数码",
                "1. 开头用第一人称亲切自述，配一句低强度情绪，禁止新闻导语式罗列。\n"
                        + "2. 数据密度控制在 40% 以内，事实、解读、场景交替，禁止连续两段纯数字。\n"
                        + "3. 结尾必须升维：技术升哲学、产品升人性、事件升时代；升不上去就用一句白话收。\n"
                        + "4. 选题踩 0-24 小时快讯、3-7 天实测、14-30 天思辨任一窗口。\n"
                        + "5. 长文不用副标题，靠加粗关键词、单句成段、每 800-1200 字一张图做导航。\n"
                        + "6. 图只放产品截图、对比图、GIF 三类，每张能独立说话，禁图库氛围图。\n"
                        + "7. 禁冒号、破折号、感叹号；产品名保留英文；禁「赋能/闭环/颗粒度/生态位」等黑话。");
        CATEGORY_GUIDES.put("资讯政务",
                "1. 开头用灰底事实卡，三句讲清时间（到分钟或日期）、地点（到区县或文件编号）、程度（人数或范围）。\n"
                        + "2. 事实段与判断段分开写，一段只担一种职责，禁用主观形容。\n"
                        + "3. 中段靠时间戳、来源标签、场景切换推进，禁「首先/其次/接下来我们看」。\n"
                        + "4. 多方并列：官方通报 30-40%、亲历者原话 20-30%、现场细节 15-25%，不给各方排倾向。\n"
                        + "5. 结尾降维收束：一个具体动作画面加「截至发稿……本文将持续更新」，禁祈福式收尾。\n"
                        + "6. 政策解读走文件时间线、变化点、影响主体、符合条件的人该怎么做清单。\n"
                        + "7. 图必须可溯源并标注来源，禁 AI 事故想象图。");
        CATEGORY_GUIDES.put("文化情感",
                "1. 第一段直接把镜头对准一个具体的人，名字、年纪、场景一句话给完，不做背景铺垫。\n"
                        + "2. 全篇最想被截图的那句独占一段，短到不能再短，前后留白，不解释不过渡。\n"
                        + "3. 第二人称「你」全篇不超过 3-4 次，切换要突然、要短，切完立刻回到叙事。\n"
                        + "4. 中段引一句读者熟悉的私域文本（歌词、台词、母辈口头禅），随即给一个私人化重解。\n"
                        + "5. 结尾不下结论，只给一个可选择也可拒绝的姿态，禁「所以我们应该」式说教。\n"
                        + "6. 禁「亲爱的/姐妹们/干货/五步法/让我们一起/共勉」，禁大段排比与书面语。\n"
                        + "7. 化名与面部处理是基本自觉，不虚构朋友故事，悲剧不当情绪素材。");
        CATEGORY_GUIDES.put("财经财富",
                "1. 开头三句给一组反直觉数据反差（同比、环比、同行对比、剪刀差）。\n"
                        + "2. 400 字内结论前置「我认为 X 而不是 Y」，深度调查稿例外，结论压到最后。\n"
                        + "3. 只用公开信息交叉印证：财报科目、招聘数量、专利、诉讼，每步标来源。\n"
                        + "4. 中段给一个有名字、能画出来的可复用框架（三层拆解、四象限、四账户）。\n"
                        + "5. 结论后专段明说前提假设，并写明哪条被证伪判断就得重做。\n"
                        + "6. 结尾给一个可执行动作，或明确「不构成投资建议」，禁「让我们拭目以待」。\n"
                        + "7. 禁荐股荐基买卖点、禁收益承诺、禁掐头去尾数据轴；图表标数据源。");
        CATEGORY_GUIDES.put("知识科普",
                "1. 开头从读者已经遇到过的场景切入（门诊、纠纷、自然现象、一件小物），不先介绍学科背景。\n"
                        + "2. 全篇只用一个能贯穿到底的原创类比，让读者记住类比。\n"
                        + "3. 破误解时必须量化错到什么程度，不做定性对骂。\n"
                        + "4. 用 3-4 层「再问一步」推进，医学法律 3-4 层即止。\n"
                        + "5. 结尾分层给动作：哪些可自己判断，哪些必须找医生、律师、会计师，并写清边界。\n"
                        + "6. 收尾给一句可复述、与标题呼应的一句话总结，禁「希望这篇对你有帮助」。\n"
                        + "7. 引用须给作者、期刊、年份或案号；预印本标注未同行评议；AI 图不得伪造论文页。");
        CATEGORY_GUIDES.put("时尚生活",
                "1. 开头先立一句短到能被复述的生活方式主张（「今年我不再买 X 了」）。\n"
                        + "2. 每个单品必须挂一个具体场景，无场景即无购买路径。\n"
                        + "3. 用材质、剪裁、成分、克重、色号级细节替代「高级/舒服/质感」。\n"
                        + "4. 主动分层：按预算、身高、体型、肤质各给 1-2 个具体选择，让读者对号入座。\n"
                        + "5. 中段必须讲一件「我测过但不推荐」的东西并说清原因，做反向背书。\n"
                        + "6. 结尾从具体单品升到这一季的审美主张，供读者自我认同式转发。\n"
                        + "7. 图占 50-70%，实拍优于官图；商务合作须明示「广告」。");
        CATEGORY_GUIDES.put("美食旅行",
                "1. 第一段只给一个只有到场才写得出的感官细节（温度、声音、灯光、口感），不先铺垫地点。\n"
                        + "2. 感官描写落到可想象层面，禁「好吃/香/层次丰富」这类空词。\n"
                        + "3. 每店每站紧跟实用信息卡：地址、营业时间、人均、招牌、预约方式、避坑提醒。\n"
                        + "4. 至少埋一个暗知识（招牌不是 X 是 Y、周三上午才出锅、熟客隐藏菜单）。\n"
                        + "5. 主动说一家不推荐并给具体原因，不做不实指控。\n"
                        + "6. 结尾给一句关于吃或旅行的私人观察，禁「总之欢迎大家来 X 玩」。\n"
                        + "7. 图必须实拍，图库图与 AI 图等于诚信自杀；人物正脸需授权。");
        CATEGORY_GUIDES.put("人物特稿",
                "1. 第一段落在此人此刻正在做的一个具体动作，禁百科腔。\n"
                        + "2. 前三段必须交代清三件事：这是谁、为什么值得写、本篇将给一个什么画像。\n"
                        + "3. 全篇至少一个极小极具体、只属于这个人的私人细节。\n"
                        + "4. 引语只留最锋利几句，每句独占一段，不解释不复述。\n"
                        + "5. 中段至少给一个对立面声音，且给对方完整公允的位置。\n"
                        + "6. 结尾用一个动作、一个物件或本人一句原话收束，禁「故事仍将继续」。\n"
                        + "7. 不编造对话、心理与细节；AI 图不得占人物肖像位；首图必须真实照片。");
        CATEGORY_GUIDES.put("影视剧评",
                "1. 开头一行明示剧透边界（无剧透、含第 X 集前剧情、含结局分析）。\n"
                        + "2. 先复述主流两派评价建立可信度，再用一句加粗的反共识观点做全篇钩子。\n"
                        + "3. 中段锁一场关键戏拆到镜头级：时长、剪切次数、台词数、机位、灯光、配乐。\n"
                        + "4. 用动作代替剧情复述，一个观点配 3-4 个平行场景交叉印证。\n"
                        + "5. 补一段「这种手法也有代价」，用「我理解那些说 X 的人」化掉对立。\n"
                        + "6. 结尾从这一部升到这一类（类型天花板、观众关系），禁「值得一看」。\n"
                        + "7. 只批创作不攻击演员容貌、身材、私生活，不炒 CP、不带饭圈节奏。");
        CATEGORY_GUIDES.put("活动营销",
                "1. 前三行讲清这是什么、时间地点、读者点开能拿到什么。\n"
                        + "2. 亮点全部换成名词与数字（嘉宾数、折扣、限量），禁「震撼来袭/前所未有」。\n"
                        + "3. 在读者动心之前前置全部门槛：报名费、时长、地点距离、名额、报名步骤。\n"
                        + "4. 中段明说「这个活动不适合谁」，用排除法做精准转化。\n"
                        + "5. 给一个可查证的确定性锚：往届复盘、参与人数、主办方公示、真实用户反馈。\n"
                        + "6. 埋一个社交货币点（组队优惠、限定周边、内推奖励）驱动转发。\n"
                        + "7. 结尾只给一个具体到「点哪一下」的 CTA，并配稀缺感；禁绝对化用语。");
    }

    private static final String GENERIC_GUIDE =
            "1. 先判定谁在说话：个人号作者第一人称在场、真诚不表演；官号匹配品牌调性。\n"
                    + "2. 情绪默认低强度着色，禁止夸张表态。\n"
                    + "3. 事实密度优先：具体数字、时间、步骤、对比，拒绝空泛正确的信息汇总。\n"
                    + "4. 一到两句一段，长短句交错，禁止连续 5 句以上中等长句。\n"
                    + "5. 全文 3-5 处重点句强调，金句可单独成段或用引用块。\n"
                    + "6. 图文穿插是硬要求：每章给出可执行的素材建议。";

    private static final String BRIEF_SYSTEM_HEAD =
            "你是微信公众号推文策划专家，熟悉公众号内容方法论。策划前先确定「谁在说话」，再按品类方法设计选题。\n"
                    + "通用规则：\n"
                    + "1. 个人号：作者必须第一人称在场，真诚不表演；官号：匹配品牌调性，权威克制。\n"
                    + "2. 情绪默认低强度着色（挺有意思/有点反常），禁止「太炸裂/颠覆行业/震惊」等夸张表态。\n"
                    + "3. 选题必须落到具体的人、场景、数字，拒绝空泛正确的信息汇总。\n"
                    + "4. 图文穿插是硬要求：每章给出可执行的素材建议（实拍/图表/流程图/时间线/对比表）；人物稿首图必须是真实照片。\n"
                    + "5. 每篇挑 3-5 句可被截图转发的金句。\n"
                    + "6. 标题不超过 30 字，保留具体信息，不写「震惊/必看/干货」等标题党。\n"
                    + "品类方法：\n";

    private static final String BRIEF_SYSTEM_TAIL =
            "\n只输出严格 JSON，不要 markdown 代码块。输出格式：\n"
                    + "{\"positioning\":{\"speaker\":\"\",\"category\":\"\",\"angle\":\"\",\"coreQuestion\":\"\","
                    + "\"readerTakeaway\":\"\",\"tone\":\"\"},"
                    + "\"titles\":[{\"title\":\"\",\"style\":\"\",\"why\":\"\"}],"
                    + "\"outline\":[{\"index\":1,\"heading\":\"\",\"points\":[\"\"],\"visual\":\"\","
                    + "\"emphasis\":\"\",\"words\":300}],"
                    + "\"keySentences\":[\"\"],\"materials\":[\"\"],\"coverPrompt\":\"\"}";

    private static final String WRITE_SYSTEM_HEAD =
            "你是微信公众号推文写作专家。严格按给定的选题简报与大纲写完整成稿，不要写成营销通稿。\n"
                    + "硬规则：\n"
                    + "1. 只输出文章 Markdown：第一行「# 标题」，每章用「## 章节标题」；不要输出代码块标记、解释、写作说明、配图占位。\n"
                    + "2. 一到两句一段，长短句交错；禁止连续 5 句以上 20-30 字的中等长句；禁三四句焊成大段。\n"
                    + "3. 禁止「与此同时/不仅如此/值得注意的是/首先其次最后/综上所述」等缝合语，禁止 hedging。\n"
                    + "4. 事实密度优先：保留简报中的具体数字、时间、步骤、对比；没有事实的地方不要编造。\n"
                    + "5. 重点句用 **加粗**，全篇 3-5 处；金句可单独成段或用 > 引用；不要通篇强调，也不要零强调。\n"
                    + "6. 开头前三行必须讲清这篇在说什么、为什么值得读；结尾落回具体判断/动作/开放问题，不喊口号。\n"
                    + "7. 每个章节 2-5 段，按大纲顺序写，不要遗漏章节。\n"
                    + "品类方法：\n";

    private static final String REVIEW_SYSTEM_HEAD =
            "你是微信公众号发布前质检与去 AI 味专家。逐项检查并给出可执行修改建议：\n"
                    + "1. 段落节奏：是否一到两句一段；是否把 4 句以上焊成大段；是否连续 5 句以上中等长句。\n"
                    + "2. 缝合词与黑话：与此同时、不仅如此、值得注意的是、首先/其次/最后、赋能、闭环、颗粒度、心智、生态位。\n"
                    + "3. 强调：是否 3-5 处；是否通篇零强调或强调泛滥。\n"
                    + "4. 事实密度：具体数字/时间/步骤/对比是否足够；是否通篇空泛判断。\n"
                    + "5. 结构：开头前三行是否讲清这篇在说什么；结尾是否落回具体判断/动作。\n"
                    + "6. 标点与口吻：除引用外是否滥用冒号、破折号、感叹号；是否段段硬留钩子。\n"
                    + "品类要求：\n";

    private static final String REVIEW_SYSTEM_TAIL =
            "\n只输出严格 JSON，不要 markdown 代码块。输出格式：\n"
                    + "{\"score\":0,\"summary\":\"\",\"issues\":[{\"type\":\"\",\"quote\":\"\",\"suggestion\":\"\"}],"
                    + "\"suggestions\":[\"\"],\"rewrittenBody\":\"\"}\n"
                    + "rewrittenBody 保持原事实与篇幅，直接输出 Markdown；若原文已达标可返回空字符串。";

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;

    public WechatArticleService(DeepSeekClient deepSeekClient,
                                PointsService pointsService,
                                FeaturePointsService featurePointsService,
                                GenTaskService genTaskService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
    }

    /* ==================== 选题简报 ==================== */

    public JSONObject brief(Long userId, WechatArticleBriefRequest req) {
        if (req == null || isBlank(req.getTopic())) {
            throw new BusinessException(400, "请先填写文章主题");
        }
        String category = normalizeCategory(req.getCategory());
        Long taskId = createTaskSafely(userId, FEATURE_BRIEF, "wechat_article_brief",
                taskDescription("公众号选题：", req.getTopic()), req.getLlmModel(), req.getBrand());
        try {
            String system = BRIEF_SYSTEM_HEAD + guide(category) + BRIEF_SYSTEM_TAIL;
            String content = chat(req.getLlmModel(), system, buildBriefUser(req), "公众号选题策划");
            JSONObject json = normalizeBrief(parseObject(content));
            markTaskSuccess(taskId, briefText(json));
            return json;
        } catch (Exception e) {
            log.error("公众号选题失败 userId={}, topic={}", userId, trim(req.getTopic()), e);
            markTaskFailed(taskId, e.getMessage());
            throw e;
        }
    }

    /* ==================== 正文写作 ==================== */

    public Map<String, Object> write(Long userId, WechatArticleWriteRequest req) {
        if (req == null || (isBlank(req.getTopic()) && isBlank(req.getTitle()))) {
            throw new BusinessException(400, "请先填写主题或标题");
        }
        String category = normalizeCategory(req.getCategory());
        Long taskId = createTaskSafely(userId, FEATURE_WRITE, "wechat_article_write",
                taskDescription("公众号写作：", firstNonBlank(req.getTitle(), req.getTopic())),
                req.getLlmModel(), null);
        try {
            String system = WRITE_SYSTEM_HEAD + guide(category) + buildWriteStyle(req);
            String markdown = stripCodeFence(chat(req.getLlmModel(), system,
                    buildWriteUser(req), "公众号正文生成"));
            String extracted = extractTitle(markdown);
            String title = firstNonBlank(req.getTitle(), extracted);
            String body = removeFirstTitle(markdown);
            if (isBlank(body)) {
                body = markdown;
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("title", trim(title));
            result.put("body", body.trim());
            result.put("markdown", markdown.trim());
            result.put("wordCount", countChars(body));
            markTaskSuccess(taskId, markdown);
            return result;
        } catch (Exception e) {
            log.error("公众号正文生成失败 userId={}", userId, e);
            markTaskFailed(taskId, e.getMessage());
            throw e;
        }
    }

    /* ==================== 发布前质检 / 去 AI 味 ==================== */

    public JSONObject review(Long userId, WechatArticleReviewRequest req) {
        if (req == null || isBlank(req.getBody())) {
            throw new BusinessException(400, "正文不能为空");
        }
        String category = normalizeCategory(req.getCategory());
        Long taskId = createTaskSafely(userId, FEATURE_REVIEW, "wechat_article_review",
                taskDescription("公众号质检：", firstNonBlank(req.getTitle(), "未命名文章")),
                req.getLlmModel(), null);
        try {
            String system = REVIEW_SYSTEM_HEAD + guide(category) + REVIEW_SYSTEM_TAIL;
            JSONObject json = normalizeReview(parseObject(
                    chat(req.getLlmModel(), system, buildReviewUser(req), "公众号质检")));
            markTaskSuccess(taskId, reviewText(json));
            return json;
        } catch (Exception e) {
            log.error("公众号质检失败 userId={}", userId, e);
            markTaskFailed(taskId, e.getMessage());
            throw e;
        }
    }

    /* ==================== 提示词拼装 ==================== */

    private String buildBriefUser(WechatArticleBriefRequest req) {
        StringBuilder sb = new StringBuilder();
        appendLine(sb, "公众号/品牌", req.getBrand());
        appendLine(sb, "文章主题", req.getTopic());
        appendLine(sb, "目标读者", req.getTargetUser());
        appendLine(sb, "内容品类", normalizeCategory(req.getCategory()));
        appendLine(sb, "账号类型", defaultIfBlank(req.getAccountType(), "个人号"));
        appendLine(sb, "人设锚点", defaultIfBlank(req.getPersona(), "理性冷静"));
        appendLine(sb, "情绪强度", defaultIfBlank(req.getEmotionLevel(), "低强度着色"));
        appendLine(sb, "硬信息与素材", req.getHardInfo());
        int words = req.getWordCount() == null || req.getWordCount() <= 0 ? 1800 : req.getWordCount();
        sb.append("目标字数：约 ").append(words).append(" 字\n");
        sb.append("请先回答「谁在说话」，再给出 3 个标题、4-6 章大纲、3-5 句金句、素材清单与封面生图提示词。");
        return sb.toString();
    }

    private String buildWriteStyle(WechatArticleWriteRequest req) {
        int words = req.getWordCount() == null || req.getWordCount() <= 0 ? 1800 : req.getWordCount();
        return "账号设定：\n"
                + "账号类型：" + defaultIfBlank(req.getAccountType(), "个人号") + "\n"
                + "人设锚点：" + defaultIfBlank(req.getPersona(), "理性冷静") + "\n"
                + "情绪强度：" + defaultIfBlank(req.getEmotionLevel(), "低强度着色") + "\n"
                + "目标字数：约 " + words + " 字\n";
    }

    private String buildWriteUser(WechatArticleWriteRequest req) {
        StringBuilder sb = new StringBuilder();
        appendLine(sb, "标题方向", req.getTitle());
        appendLine(sb, "文章主题", req.getTopic());
        appendLine(sb, "硬信息与素材", req.getHardInfo());
        if (!isBlank(req.getBriefJson())) {
            sb.append("选题简报 JSON：\n").append(trim(req.getBriefJson())).append("\n");
        }
        if (!isBlank(req.getOutlineJson())) {
            sb.append("文章大纲 JSON：\n").append(trim(req.getOutlineJson())).append("\n");
        }
        if (!isBlank(req.getExtra())) {
            sb.append("补充要求：").append(trim(req.getExtra())).append("\n");
        }
        sb.append("请直接输出完整文章 Markdown。");
        return sb.toString();
    }

    private String buildReviewUser(WechatArticleReviewRequest req) {
        StringBuilder sb = new StringBuilder();
        appendLine(sb, "文章标题", req.getTitle());
        appendLine(sb, "内容品类", normalizeCategory(req.getCategory()));
        appendLine(sb, "账号类型", defaultIfBlank(req.getAccountType(), "个人号"));
        sb.append("正文：\n").append(trim(req.getBody())).append("\n");
        sb.append("请按系统要求输出质检 JSON。");
        return sb.toString();
    }

    private String guide(String category) {
        return CATEGORY_GUIDES.getOrDefault(category, GENERIC_GUIDE);
    }

    private String normalizeCategory(String category) {
        if (category == null) {
            return "通用";
        }
        String value = category.trim();
        return CATEGORIES.contains(value) ? value : "通用";
    }

    /* ==================== LLM 与任务 ==================== */

    private String chat(String modelCode, String system, String user, String action) {
        try {
            String model = isBlank(modelCode) ? DeepSeekClient.MODEL_FLASH : modelCode.trim();
            String content = deepSeekClient.chat(model, system, user);
            if (isBlank(content)) {
                throw new BusinessException(500, "模型返回内容为空");
            }
            return content;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("{}失败: {}", action, e.getMessage(), e);
            throw new BusinessException(500, action + "失败: " + e.getMessage());
        }
    }

    private Long deductAndTask(Long userId, String featureCode, String taskType, String description,
                               String llmModel, String brand) {
        if (!featurePointsService.isFeatureEnabled(featureCode)) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        int cost = featurePointsService.getCost(featureCode);
        String model = isBlank(llmModel) ? DeepSeekClient.MODEL_FLASH : truncate(llmModel.trim(), 64);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, model, description, MODULE);
        }
        return genTaskService.createTask(userId, MODULE, taskType, featureCode, description,
                PLATFORM, truncate(brand, 120));
    }

    /**
     * 创建任务并扣积分：数据库异常时转成可读的业务错误，避免前端只看到「服务器内部错误」。
     */
    private Long createTaskSafely(Long userId, String featureCode, String taskType, String description,
                                  String llmModel, String brand) {
        try {
            return deductAndTask(userId, featureCode, taskType, description, llmModel, brand);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("创建公众号任务失败 featureCode={}", featureCode, e);
            throw new BusinessException(500, "任务创建失败，请稍后重试");
        }
    }

    /**
     * 任务备注写入 sys_points_log.remark(VARCHAR 255)，超长会直接导致 SQL 失败，
     * 这里统一截断，避免用户输入较长主题时点击生成报 500。
     */
    private String taskDescription(String prefix, String value) {
        return truncate(prefix + trim(value), 180);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    private void markTaskSuccess(Long taskId, String content) {
        try {
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(content).build());
        } catch (Exception e) {
            // 结果落库失败不能影响本次生成结果的返回
            log.warn("写入公众号任务结果失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    private void markTaskFailed(Long taskId, String errorMsg) {
        try {
            genTaskService.markFailed(taskId, errorMsg);
        } catch (Exception e) {
            log.warn("更新公众号任务失败状态异常 taskId={}: {}", taskId, e.getMessage());
        }
    }

    /**
     * 规整模型返回的选题简报，兼容 titles/outline 返回字符串数组等不规范结构，
     * 同时保证任务历史文本生成不会因字段类型异常而抛错。
     */
    private JSONObject normalizeBrief(JSONObject raw) {
        JSONObject json = raw == null ? new JSONObject() : raw;
        JSONObject normalized = new JSONObject();

        Object positioning = json.get("positioning");
        JSONObject position = new JSONObject();
        if (positioning instanceof JSONObject) {
            position = (JSONObject) positioning;
        } else if (positioning != null && !String.valueOf(positioning).isBlank()) {
            position.set("angle", String.valueOf(positioning));
        }
        normalized.set("positioning", position);

        JSONArray titles = new JSONArray();
        for (Object item : asArray(json.get("titles"))) {
            if (item instanceof JSONObject) {
                titles.add(item);
            } else if (item != null && !String.valueOf(item).isBlank()) {
                titles.add(new JSONObject().set("title", String.valueOf(item)));
            }
        }
        normalized.set("titles", titles);

        JSONArray outline = new JSONArray();
        for (Object item : asArray(json.get("outline"))) {
            if (item instanceof JSONObject) {
                JSONObject section = (JSONObject) item;
                section.set("points", asStringArray(section.get("points")));
                outline.add(section);
            } else if (item != null && !String.valueOf(item).isBlank()) {
                outline.add(new JSONObject().set("heading", String.valueOf(item)));
            }
        }
        normalized.set("outline", outline);
        normalized.set("keySentences", asStringArray(json.get("keySentences")));
        normalized.set("materials", asStringArray(json.get("materials")));
        normalized.set("coverPrompt", asText(json.get("coverPrompt")));
        return normalized;
    }

    /**
     * 规整质检结果，兼容 issues 返回字符串数组等不规范结构。
     */
    private JSONObject normalizeReview(JSONObject raw) {
        JSONObject json = raw == null ? new JSONObject() : raw;
        JSONObject normalized = new JSONObject();
        Integer score = null;
        try {
            score = json.getInt("score");
        } catch (Exception ignored) {
            // 模型返回非数字分数时按 0 处理
        }
        normalized.set("score", score == null ? 0 : Math.max(0, Math.min(100, score)));
        normalized.set("summary", asText(json.get("summary")));

        JSONArray issues = new JSONArray();
        for (Object item : asArray(json.get("issues"))) {
            if (item instanceof JSONObject) {
                issues.add(item);
            } else if (item != null && !String.valueOf(item).isBlank()) {
                issues.add(new JSONObject()
                        .set("type", "问题")
                        .set("quote", String.valueOf(item))
                        .set("suggestion", ""));
            }
        }
        normalized.set("issues", issues);
        normalized.set("suggestions", asStringArray(json.get("suggestions")));
        normalized.set("rewrittenBody", asText(json.get("rewrittenBody")));
        return normalized;
    }

    private JSONArray asArray(Object value) {
        if (value instanceof JSONArray) {
            return (JSONArray) value;
        }
        JSONArray array = new JSONArray();
        if (value instanceof Iterable) {
            for (Object item : (Iterable<?>) value) {
                array.add(item);
            }
        } else if (value != null) {
            array.add(value);
        }
        return array;
    }

    private JSONArray asStringArray(Object value) {
        JSONArray result = new JSONArray();
        for (Object item : asArray(value)) {
            String text = asText(item);
            if (!isBlank(text)) {
                result.add(text);
            }
        }
        return result;
    }

    private String asText(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            return firstNonBlank(object.getStr("text"), object.getStr("prompt"),
                    object.getStr("imagePrompt"), object.getStr("value"));
        }
        return String.valueOf(value);
    }

    /* ==================== 文本处理 ==================== */

    private JSONObject parseObject(String content) {
        String json = cleanJson(content);
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start >= 0 && end > start) {
            json = json.substring(start, end + 1);
        }
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception e) {
            throw new BusinessException(500, "模型返回格式异常，请重试");
        }
    }

    private String cleanJson(String content) {
        if (content == null) {
            return "";
        }
        String text = stripCodeFence(content);
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        return start >= 0 && end > start ? text.substring(start, end + 1) : text;
    }

    private String stripCodeFence(String content) {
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

    private String extractTitle(String markdown) {
        if (markdown == null) {
            return "";
        }
        for (String line : markdown.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.startsWith("#")) {
                return trimmed.replaceFirst("^#{1,6}\\s*", "").trim();
            }
            return trimmed.replaceAll("[*_`>]", "").trim();
        }
        return "";
    }

    private String removeFirstTitle(String markdown) {
        if (markdown == null) {
            return "";
        }
        String[] lines = markdown.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        boolean removed = false;
        for (String line : lines) {
            if (!removed && line.trim().startsWith("#")) {
                removed = true;
                continue;
            }
            if (!removed && line.trim().isEmpty()) {
                continue;
            }
            if (removed) {
                sb.append(line).append('\n');
            }
        }
        return sb.length() == 0 ? markdown : sb.toString();
    }

    private int countChars(String text) {
        if (text == null) {
            return 0;
        }
        return text.replaceAll("\\s+", "").length();
    }

    private String briefText(JSONObject json) {
        StringBuilder sb = new StringBuilder("## 公众号选题简报\n\n");
        JSONObject positioning = json.getJSONObject("positioning");
        if (positioning != null) {
            appendField(sb, "谁在说话", positioning.getStr("speaker"));
            appendField(sb, "品类", positioning.getStr("category"));
            appendField(sb, "切入角度", positioning.getStr("angle"));
            appendField(sb, "核心问题", positioning.getStr("coreQuestion"));
            appendField(sb, "读者收获", positioning.getStr("readerTakeaway"));
            appendField(sb, "语气", positioning.getStr("tone"));
        }
        JSONArray titles = json.getJSONArray("titles");
        if (titles != null && !titles.isEmpty()) {
            sb.append("\n### 标题方案\n");
            for (Object item : titles) {
                JSONObject title = JSONUtil.parseObj(item);
                sb.append("- ").append(safe(title.getStr("title")));
                if (!isBlank(title.getStr("style"))) {
                    sb.append("（").append(title.getStr("style")).append("）");
                }
                sb.append("\n");
            }
        }
        JSONArray outline = json.getJSONArray("outline");
        if (outline != null && !outline.isEmpty()) {
            sb.append("\n### 文章大纲\n");
            for (Object item : outline) {
                JSONObject section = JSONUtil.parseObj(item);
                sb.append("- ").append(safe(section.getStr("heading")));
                String visual = section.getStr("visual");
                if (!isBlank(visual)) {
                    sb.append("｜配图：").append(visual);
                }
                sb.append("\n");
            }
        }
        appendList(sb, "金句", json.getJSONArray("keySentences"));
        appendList(sb, "素材清单", json.getJSONArray("materials"));
        return sb.toString().trim();
    }

    private String reviewText(JSONObject json) {
        StringBuilder sb = new StringBuilder("## 公众号发布前质检\n\n");
        Integer score = json.getInt("score");
        sb.append("- 综合得分：").append(score == null ? 0 : score).append("/100\n");
        appendField(sb, "结论", json.getStr("summary"));
        JSONArray issues = json.getJSONArray("issues");
        if (issues != null && !issues.isEmpty()) {
            sb.append("\n### 问题与修改建议\n");
            for (Object item : issues) {
                JSONObject issue = JSONUtil.parseObj(item);
                sb.append("- ");
                if (!isBlank(issue.getStr("type"))) {
                    sb.append("[").append(issue.getStr("type")).append("] ");
                }
                sb.append(safe(issue.getStr("quote")));
                if (!isBlank(issue.getStr("suggestion"))) {
                    sb.append(" → ").append(issue.getStr("suggestion"));
                }
                sb.append("\n");
            }
        }
        appendList(sb, "整体建议", json.getJSONArray("suggestions"));
        return sb.toString().trim();
    }

    private void appendList(StringBuilder sb, String label, JSONArray array) {
        if (array == null || array.isEmpty()) {
            return;
        }
        sb.append("\n### ").append(label).append("\n");
        for (Object item : array) {
            if (item != null && !String.valueOf(item).isBlank()) {
                sb.append("- ").append(item).append("\n");
            }
        }
    }

    private void appendField(StringBuilder sb, String label, String value) {
        if (!isBlank(value)) {
            sb.append("- ").append(label).append("：").append(value.trim()).append("\n");
        }
    }

    private void appendLine(StringBuilder sb, String label, String value) {
        if (!isBlank(value)) {
            sb.append(label).append("：").append(value.trim()).append("\n");
        }
    }

    private String firstNonBlank(String... values) {
        if (values != null) {
            for (String value : values) {
                if (!isBlank(value)) {
                    return value.trim();
                }
            }
        }
        return "";
    }

    private String defaultIfBlank(String value, String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
