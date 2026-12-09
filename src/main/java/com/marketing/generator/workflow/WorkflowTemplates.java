package com.marketing.generator.workflow;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 内置工作流模板。MVP 提供 3 个 P0 模板，后续可通过管理端扩展。
 */
public final class WorkflowTemplates {

    private WorkflowTemplates() {
    }

    public static List<WorkflowDefinition> all() {
        return List.of(xhsNotePack(), douyinProductVideo(), wechatArticlePack(),
                ecommerceLaunchPack(), brandWeeklyPack());
    }

    /* ==================== 小红书图文种草包 ==================== */

    public static WorkflowDefinition xhsNotePack() {
        WorkflowDefinition def = base("xhs_note_pack", "小红书图文种草包", "content", "grow",
                "一次生成标题、正文、封面与配图，适合日更种草笔记", 120);
        def.getInputSchema().addAll(List.of(
                field("topic", "主题/产品名", "text", true, "例如：敏感肌氨基酸洁面"),
                field("sellingPoints", "核心卖点", "textarea", false, "每行一条，最多 5 条"),
                select("audience", "目标人群", List.of("学生党", "职场人", "宝妈", "敏感肌")),
                radio("tone", "语气", List.of("真诚种草", "专业测评", "轻松日常"), "真诚种草"),
                field("brandId", "品牌", "brand", false, null),
                imageUpload("referenceImages", "参考图", 3),
                radio("imageCount", "配图数量", List.of("2", "4", "6"), "4"),
                boolField("withAudio", "生成口播音频", false),
                field("voiceId", "音色", "voice", false, null),
                boolField("withPublish", "保存为发布草稿", false)
        ));

        def.getSteps().add(textStep("angle", "选题与切入角度", "marketing:generate",
                "你是资深小红书内容策划。根据主题、卖点、人群与语气，输出 3 个差异化选题角度，每个角度包含一句钩子。不要使用极限词。",
                "主题：${input.topic}\n卖点：${input.sellingPoints}\n人群：${input.audience}\n语气：${input.tone}\n"
                        + "请输出 3 个选题角度，编号列出，每个不超过 40 字。",
                out("angles", "text", "选题角度", false), false));

        WorkflowDefinition.StepDef copy = textStep("copy", "标题、正文与标签", "marketing:generate",
                "你是小红书爆款文案专家。根据选题角度写 3 个标题、1 篇 300-500 字正文、8 个话题标签。"
                        + "语气自然真实，不编造未提供的功效，不使用极限词。只输出 JSON，不要 Markdown 代码块。",
                "选题角度：\n${steps.angle.angles}\n"
                        + "请输出 JSON：{\"titles\":[\"标题1\",\"标题2\",\"标题3\"],\"body\":\"正文\",\"tags\":[\"#话题1\"]}",
                out("titles", "text", "标题候选", false),
                out("body", "text", "正文", false),
                out("tags", "text", "话题标签", false));
        copy.getParams().put("jsonFields", List.of("titles", "body", "tags"));
        copy.getParams().put("jsonLabels", Map.of("titles", "标题候选", "body", "正文", "tags", "话题标签"));
        def.getSteps().add(copy);

        WorkflowDefinition.StepDef cover = imageStep("cover", "封面图", "copy", 1, "封面图");
        cover.getParams().put("aspectRatio", "3:4");
        cover.getParams().put("promptTemplate",
                "小红书封面，主题：${input.topic}，风格干净明亮，突出主体，真实生活感，画面不出现文字，比例 3:4。");
        def.getSteps().add(cover);

        WorkflowDefinition.StepDef images = imageStep("images", "正文配图", "copy", -1, "配图");
        images.getParams().put("aspectRatio", "1:1");
        images.getParams().put("count", "${input.imageCount}");
        images.getParams().put("promptTemplate",
                "小红书配图第 ${index} 张，主题：${input.topic}，与封面风格一致，真实生活感，画面不出现文字，比例 1:1。");
        def.getSteps().add(images);

        WorkflowDefinition.StepDef audio = new WorkflowDefinition.StepDef();
        audio.setKey("audio");
        audio.setType("TTS");
        audio.setName("口播音频");
        audio.setDependsOn(List.of("copy"));
        audio.setOptional(true);
        audio.setDefaultEnabled(false);
        audio.setFeatureCode("voice_tts");
        audio.setParams(params("text", "${steps.copy.body}", "voiceId", "${input.voiceId}"));
        audio.setOutputs(List.of(out("audio", "audio", "口播音频", false)));
        def.getSteps().add(audio);

        def.getSteps().add(auditStep("audit", "内容质检", List.of("copy", "images"),
                "${steps.copy.titles}\n${steps.copy.body}"));

        WorkflowDefinition.StepDef publish = publishStep("publish", "保存发布草稿", List.of("audit"), "xiaohongshu");
        publish.setDefaultEnabled(false);
        def.getSteps().add(publish);
        return def;
    }

    /* ==================== 抖音短视频带货包 ==================== */

    public static WorkflowDefinition douyinProductVideo() {
        WorkflowDefinition def = base("douyin_product_video", "抖音短视频带货包", "video", "sell",
                "从卖点、分镜到视频片段与成片，一次完成带货短视频", 720);
        def.getInputSchema().addAll(List.of(
                field("productName", "商品名", "text", true, "例如：便携榨汁杯"),
                field("sellingPoints", "核心卖点", "textarea", true, "每行一条"),
                imageUpload("productImages", "商品图", 3),
                radio("duration", "视频时长", List.of("15", "30", "45"), "30"),
                radio("aspectRatio", "画面比例", List.of("9:16", "16:9"), "9:16"),
                select("style", "风格", List.of("清爽真实", "专业测评", "剧情种草")),
                field("voiceId", "音色", "voice", false, null),
                boolField("withAudio", "口播配音", true),
                boolField("withCompose", "自动合成成片", true),
                boolField("withPublish", "保存为发布草稿", false)
        ));

        def.getSteps().add(textStep("selling_points", "卖点提炼", "marketing:generate",
                "你是电商短视频策划。把商品卖点整理成 3-5 条可拍摄的镜头要点，每条包含画面与口播建议。",
                "商品：${input.productName}\n卖点：${input.sellingPoints}\n风格：${input.style}",
                out("text", "text", "卖点提炼", false), false));

        WorkflowDefinition.StepDef script = new WorkflowDefinition.StepDef();
        script.setKey("script");
        script.setType("VIDEO_SCRIPT");
        script.setName("分镜脚本");
        script.setDependsOn(List.of("selling_points"));
        script.setFeatureCode("video:script");
        script.setTimeoutSeconds(180);
        script.setParams(params(
                "topic", "${input.productName}",
                "sellingPoints", "${input.sellingPoints}",
                "duration", "${input.duration}",
                "aspectRatio", "${input.aspectRatio}",
                "style", "${input.style}"
        ));
        script.setOutputs(List.of(
                out("script", "text", "分镜脚本", false),
                out("shots", "json", "分镜列表", true),
                out("narration", "text", "口播文案", false)
        ));
        def.getSteps().add(script);

        WorkflowDefinition.StepDef frames = new WorkflowDefinition.StepDef();
        frames.setKey("frames");
        frames.setType("IMAGE_GENERATE");
        frames.setName("首帧图");
        frames.setDependsOn(List.of("script"));
        frames.setFeatureCode("image:generate");
        frames.setTimeoutSeconds(300);
        frames.setParams(params(
                "perShot", true,
                "aspectRatio", "${input.aspectRatio}",
                "promptTemplate", "${shot.imagePrompt}",
                "referenceImages", "${input.productImages}"
        ));
        frames.setOutputs(List.of(out("frames", "image", "首帧图", true)));
        def.getSteps().add(frames);

        WorkflowDefinition.StepDef shots = new WorkflowDefinition.StepDef();
        shots.setKey("shots");
        shots.setType("VIDEO_GENERATE");
        shots.setName("分镜视频");
        shots.setDependsOn(List.of("frames"));
        shots.setFeatureCode("video:agent");
        shots.setTimeoutSeconds(1800);
        shots.setMaxAttempts(1);
        shots.setCheckpoint(true);
        shots.setParams(params(
                "aspectRatio", "${input.aspectRatio}",
                "duration", "${input.duration}",
                "withAudio", "${input.withAudio}",
                "checkpointDefault", "skip"
        ));
        shots.setOutputs(List.of(
                out("videos", "video", "分镜视频", true),
                out("videoUrl", "video", "首个视频", false)
        ));
        def.getSteps().add(shots);

        WorkflowDefinition.StepDef voice = new WorkflowDefinition.StepDef();
        voice.setKey("voice");
        voice.setType("TTS");
        voice.setName("口播配音");
        voice.setDependsOn(List.of("script"));
        voice.setOptional(true);
        voice.setDefaultEnabled(true);
        voice.setFeatureCode("voice_tts");
        voice.setParams(params("text", "${steps.script.narration}", "voiceId", "${input.voiceId}"));
        voice.setOutputs(List.of(out("audio", "audio", "口播配音", false)));
        def.getSteps().add(voice);

        WorkflowDefinition.StepDef compose = new WorkflowDefinition.StepDef();
        compose.setKey("compose");
        compose.setType("COMPOSE");
        compose.setName("合成成片");
        compose.setDependsOn(List.of("shots", "voice"));
        compose.setOptional(true);
        compose.setDefaultEnabled(true);
        compose.setFeatureCode("video:compose");
        compose.setTimeoutSeconds(1200);
        compose.setParams(params("subtitles", true, "transition", "fade", "cover", true));
        compose.setOutputs(List.of(out("videoUrl", "video", "成片", false)));
        def.getSteps().add(compose);

        WorkflowDefinition.StepDef copy = textStep("copy", "发布文案与话题", "marketing:generate",
                "你是短视频运营。根据分镜脚本生成 1 个抖音标题、1 段发布文案、5 个话题标签。只输出 JSON。",
                "商品：${input.productName}\n分镜脚本：\n${steps.script.script}\n"
                        + "请输出 JSON：{\"title\":\"标题\",\"body\":\"发布文案\",\"tags\":[\"#话题1\"]}",
                out("title", "text", "标题", false),
                out("body", "text", "发布文案", false),
                out("tags", "text", "话题标签", false));
        copy.getParams().put("jsonFields", List.of("title", "body", "tags"));
        copy.getParams().put("jsonLabels", Map.of("title", "标题", "body", "发布文案", "tags", "话题标签"));
        def.getSteps().add(copy);

        def.getSteps().add(auditStep("audit", "内容质检", List.of("copy", "compose"),
                "${steps.copy.title}\n${steps.copy.body}"));

        WorkflowDefinition.StepDef publish = publishStep("publish", "保存发布草稿", List.of("audit"), "douyin");
        publish.setDefaultEnabled(false);
        def.getSteps().add(publish);
        return def;
    }

    /* ==================== 公众号推文包 ==================== */

    public static WorkflowDefinition wechatArticlePack() {
        WorkflowDefinition def = base("wechat_article_pack", "公众号推文包", "content", "publish",
                "从选题、大纲、正文到封面配图，一次完成一篇可发布推文", 150);
        def.getInputSchema().addAll(List.of(
                field("topic", "选题", "text", true, "例如：秋冬敏感肌护理指南"),
                field("brandId", "品牌", "brand", false, null),
                select("audience", "目标读者", List.of("泛人群", "宝妈", "职场人", "成分党")),
                radio("wordCount", "字数", List.of("800", "1500", "2500"), "1500"),
                select("style", "风格", List.of("专业科普", "温暖故事", "犀利观点")),
                field("reference", "参考素材", "textarea", false, "链接、要点或采访记录"),
                radio("imageCount", "配图数量", List.of("2", "4", "6"), "4"),
                boolField("withLayout", "生成公众号排版", false),
                field("voiceId", "音色", "voice", false, null),
                boolField("withPublish", "保存为发布草稿", false)
        ));

        def.getSteps().add(textStep("topic", "选题角度与大纲", "marketing:generate",
                "你是公众号主编。根据选题、读者与风格，输出 3 个差异化切入角度和一份结构化大纲。",
                "选题：${input.topic}\n读者：${input.audience}\n风格：${input.style}\n参考：${input.reference}\n"
                        + "请输出 3 个角度，并给出包含开场、3-5 个分点、结尾的大纲。",
                out("text", "text", "选题与大纲", false), false));

        WorkflowDefinition.StepDef article = textStep("article", "正文", "marketing:generate",
                "你是公众号资深作者。按大纲写成完整正文，结构清晰、有信息增量，不编造数据与案例，不使用极限词。",
                "选题：${input.topic}\n目标字数：${input.wordCount}\n风格：${input.style}\n"
                        + "大纲：\n${steps.topic.text}\n参考素材：${input.reference}\n请输出完整正文。",
                out("text", "text", "正文", false), false);
        article.getParams().put("maxTokens", 4000);
        def.getSteps().add(article);

        WorkflowDefinition.StepDef titles = textStep("titles", "标题与摘要", "marketing:generate",
                "你是公众号编辑。根据正文生成 3 个标题和 1 段 80 字以内摘要。只输出 JSON。",
                "正文：\n${steps.article.text}\n请输出 JSON：{\"titles\":[\"标题1\",\"标题2\",\"标题3\"],\"abstract\":\"摘要\"}",
                out("titles", "text", "标题候选", false),
                out("abstract", "text", "摘要", false));
        titles.getParams().put("jsonFields", List.of("titles", "abstract"));
        titles.getParams().put("jsonLabels", Map.of("titles", "标题候选", "abstract", "摘要"));
        def.getSteps().add(titles);

        WorkflowDefinition.StepDef cover = imageStep("cover", "封面图", "article", 1, "封面图");
        cover.getParams().put("aspectRatio", "16:9");
        cover.getParams().put("promptTemplate",
                "公众号封面，主题：${input.topic}，风格专业干净，突出主体，画面不出现文字，比例 16:9。");
        def.getSteps().add(cover);

        WorkflowDefinition.StepDef images = imageStep("images", "正文配图", "article", -1, "配图");
        images.getParams().put("aspectRatio", "16:9");
        images.getParams().put("count", "${input.imageCount}");
        images.getParams().put("promptTemplate",
                "公众号配图第 ${index} 张，主题：${input.topic}，与封面风格一致，画面不出现文字，比例 16:9。");
        def.getSteps().add(images);

        WorkflowDefinition.StepDef layout = textStep("layout", "公众号排版", "marketing:generate",
                "你是公众号排版编辑。把正文转换为适合公众号编辑器的 HTML，使用内联样式，段落清晰，重点加粗。只输出 HTML。",
                "正文：\n${steps.article.text}\n请输出可直接粘贴到公众号编辑器的 HTML 片段。",
                out("html", "text", "排版稿", false), true);
        layout.setDefaultEnabled(false);
        layout.getParams().put("maxTokens", 5000);
        def.getSteps().add(layout);

        def.getSteps().add(auditStep("audit", "内容质检", List.of("article", "images"),
                "${steps.titles.titles}\n${steps.article.text}"));

        WorkflowDefinition.StepDef publish = publishStep("publish", "保存发布草稿", List.of("audit"), "wechat");
        publish.setDefaultEnabled(false);
        def.getSteps().add(publish);
        return def;
    }

    /* ==================== 电商上新包 ==================== */

    public static WorkflowDefinition ecommerceLaunchPack() {
        WorkflowDefinition def = base("ecommerce_launch_pack", "电商上新包", "ecommerce", "launch",
                "商品卖点、套图与上架文案一次完成，适合新品上架", 240);
        def.getInputSchema().addAll(List.of(
                field("productName", "商品名", "text", true, "例如：便携榨汁杯"),
                field("sellingPoints", "核心卖点", "textarea", true, "每行一条"),
                imageUpload("productImages", "商品图", 6),
                select("targetPlatform", "目标平台", List.of("淘宝", "京东", "拼多多", "抖音")),
                select("style", "视觉风格", List.of("清爽真实", "高级质感", "生活场景")),
                radio("imageCount", "详情配图数量", List.of("2", "4", "6"), "4"),
                boolField("withDetail", "生成详情页模块", false),
                boolField("withPublish", "保存为发布草稿", false)
        ));

        def.getSteps().add(textStep("selling_points", "卖点提炼", "ecommerce:ai_write",
                "你是电商运营。根据商品与卖点，整理 5 条可用于商品页的卖点文案，每条不超过 20 字。",
                "商品：${input.productName}\n卖点：${input.sellingPoints}\n平台：${input.targetPlatform}",
                out("text", "text", "卖点文案", false), false));

        WorkflowDefinition.StepDef productSet = imageStep("product_set", "商品套图", "selling_points", 7, "套图");
        productSet.setFeatureCode("ecommerce:product_set");
        productSet.getParams().put("billingUnits", 1);
        productSet.getParams().put("aspectRatio", "1:1");
        productSet.getParams().put("referenceImages", "${input.productImages}");
        productSet.getParams().put("promptTemplate",
                "电商商品图第 ${index} 张，商品：${input.productName}，风格：${input.style}，"
                        + "保持商品外观不变，背景干净，画面不出现文字，比例 1:1。");
        def.getSteps().add(productSet);

        WorkflowDefinition.StepDef detail = new WorkflowDefinition.StepDef();
        detail.setKey("detail_page");
        detail.setType("IMAGE_GENERATE");
        detail.setName("详情页模块");
        detail.setDependsOn(List.of("selling_points"));
        detail.setOptional(true);
        detail.setDefaultEnabled(false);
        detail.setFeatureCode("ecommerce:detail_page");
        detail.setTimeoutSeconds(300);
        detail.getParams().put("count", 4);
        detail.getParams().put("billingUnits", 1);
        detail.getParams().put("aspectRatio", "1:1");
        detail.getParams().put("referenceImages", "${input.productImages}");
        detail.getParams().put("promptTemplate",
                "电商详情页模块第 ${index} 张，商品：${input.productName}，突出卖点：${steps.selling_points.text}，"
                        + "画面干净，不出现文字，比例 1:1。");
        detail.setOutputs(List.of(out("urls", "image", "详情页模块", true)));
        def.getSteps().add(detail);

        WorkflowDefinition.StepDef copy = textStep("copy", "上架文案", "marketing:generate",
                "你是电商文案。根据商品与卖点写 1 个商品标题、1 段商品描述、5 个搜索关键词。只输出 JSON。",
                "商品：${input.productName}\n卖点：${input.sellingPoints}\n平台：${input.targetPlatform}\n"
                        + "请输出 JSON：{\"title\":\"标题\",\"body\":\"描述\",\"tags\":[\"关键词1\"]}",
                out("title", "text", "商品标题", false),
                out("body", "text", "商品描述", false),
                out("tags", "text", "搜索关键词", false));
        copy.getParams().put("jsonFields", List.of("title", "body", "tags"));
        copy.getParams().put("jsonLabels", Map.of("title", "商品标题", "body", "商品描述", "tags", "搜索关键词"));
        def.getSteps().add(copy);

        WorkflowDefinition.StepDef audit = auditStep("audit", "合规质检", List.of("copy", "product_set"),
                "${steps.copy.title}\n${steps.copy.body}");
        def.getSteps().add(audit);

        WorkflowDefinition.StepDef publish = publishStep("publish", "保存发布草稿", List.of("audit"), "xiaohongshu");
        publish.setDefaultEnabled(false);
        def.getSteps().add(publish);
        return def;
    }

    /* ==================== 品牌周更包 ==================== */

    public static WorkflowDefinition brandWeeklyPack() {
        WorkflowDefinition def = base("brand_weekly_pack", "品牌周更包", "content", "publish",
                "一次完成一周多平台内容：选题矩阵、平台文案、配图与排期", 300);
        def.getInputSchema().addAll(List.of(
                field("brandId", "品牌", "brand", false, null),
                field("topic", "本周主题", "text", true, "例如：秋冬敏感肌护理"),
                field("platforms", "分发平台", "multi-select", false, null),
                imageUpload("productImages", "产品图", 3),
                radio("imageCount", "配图数量", List.of("2", "4", "6"), "4"),
                boolField("withPublish", "保存为发布草稿", false)
        ));
        def.getInputSchema().get(2).setOptions(List.of("小红书", "抖音", "公众号", "微博"));

        def.getSteps().add(textStep("matrix", "一周选题矩阵", "marketing:generate",
                "你是品牌内容策划。围绕本周主题，输出 5 条一周选题，每条包含平台、角度与一句钩子。",
                "品牌：${input.brandId}\n本周主题：${input.topic}\n平台：${input.platforms}",
                out("text", "text", "选题矩阵", false), false));

        WorkflowDefinition.StepDef xhs = textStep("copy_xhs", "小红书文案", "marketing:generate",
                "你是小红书运营。根据选题矩阵写 1 篇 300 字笔记正文、3 个标题与 5 个话题标签。",
                "主题：${input.topic}\n选题矩阵：\n${steps.matrix.text}",
                out("text", "text", "小红书文案", false), true);
        xhs.setDefaultEnabled(true);
        def.getSteps().add(xhs);

        WorkflowDefinition.StepDef wechat = textStep("copy_wechat", "公众号文案", "marketing:generate",
                "你是公众号编辑。根据选题矩阵写 1 篇 800 字推文，包含标题、摘要与正文。",
                "主题：${input.topic}\n选题矩阵：\n${steps.matrix.text}",
                out("text", "text", "公众号文案", false), true);
        wechat.setDefaultEnabled(true);
        wechat.getParams().put("billingUnits", 2);
        def.getSteps().add(wechat);

        WorkflowDefinition.StepDef images = imageStep("images", "平台配图", "matrix", -1, "配图");
        images.getParams().put("count", "${input.imageCount}");
        images.getParams().put("aspectRatio", "1:1");
        images.getParams().put("referenceImages", "${input.productImages}");
        images.getParams().put("promptTemplate",
                "品牌内容配图第 ${index} 张，主题：${input.topic}，风格统一、干净明亮，画面不出现文字，比例 1:1。");
        def.getSteps().add(images);

        def.getSteps().add(textStep("schedule", "发布排期建议", "marketing:generate",
                "你是社媒运营。根据平台与内容，给出未来 7 天的发布排期表，包含日期、平台、内容与建议时间。",
                "平台：${input.platforms}\n主题：${input.topic}",
                out("text", "text", "发布排期", false), false));

        def.getSteps().add(auditStep("audit", "合规质检", List.of("copy_xhs", "copy_wechat"),
                "${steps.copy_xhs.text}\n${steps.copy_wechat.text}"));

        WorkflowDefinition.StepDef publish = publishStep("publish", "保存发布草稿", List.of("audit"), "xiaohongshu");
        publish.setDefaultEnabled(false);
        def.getSteps().add(publish);
        return def;
    }

    /* ==================== 构造辅助 ==================== */

    private static WorkflowDefinition base(String code, String name, String category, String goal,
                                           String description, int estimatedSeconds) {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setCode(code);
        def.setName(name);
        def.setCategory(category);
        def.setGoal(goal);
        def.setDescription(description);
        def.setEstimatedSeconds(estimatedSeconds);
        def.getQualityProfiles().put("fast", Map.of("imageCount", 2, "videoShots", 2));
        def.getQualityProfiles().put("standard", Map.of("imageCount", 4, "videoShots", 3));
        def.getQualityProfiles().put("fine", Map.of("imageCount", 6, "videoShots", 5));
        return def;
    }

    private static WorkflowDefinition.FieldDef field(String key, String label, String type,
                                                     boolean required, String placeholder) {
        WorkflowDefinition.FieldDef f = new WorkflowDefinition.FieldDef();
        f.setKey(key);
        f.setLabel(label);
        f.setType(type);
        f.setRequired(required);
        f.setPlaceholder(placeholder);
        return f;
    }

    private static WorkflowDefinition.FieldDef select(String key, String label, List<String> options) {
        WorkflowDefinition.FieldDef f = field(key, label, "select", false, null);
        f.setOptions(options);
        return f;
    }

    private static WorkflowDefinition.FieldDef radio(String key, String label, List<String> options, String def) {
        WorkflowDefinition.FieldDef f = field(key, label, "radio", false, null);
        f.setOptions(options);
        f.setDefaultValue(def);
        return f;
    }

    private static WorkflowDefinition.FieldDef boolField(String key, String label, boolean def) {
        WorkflowDefinition.FieldDef f = field(key, label, "switch", false, null);
        f.setDefaultValue(def);
        return f;
    }

    private static WorkflowDefinition.FieldDef imageUpload(String key, String label, int maxCount) {
        WorkflowDefinition.FieldDef f = field(key, label, "image-upload", false, null);
        f.setMaxCount(maxCount);
        return f;
    }

    private static WorkflowDefinition.StepDef textStep(String key, String name, String featureCode,
                                                       String systemPrompt, String promptTemplate,
                                                       WorkflowDefinition.OutputDef output, boolean optional) {
        WorkflowDefinition.StepDef step = new WorkflowDefinition.StepDef();
        step.setKey(key);
        step.setType("TEXT_GENERATE");
        step.setName(name);
        step.setFeatureCode(featureCode);
        step.setOptional(optional);
        step.setParams(params("systemPrompt", systemPrompt, "promptTemplate", promptTemplate));
        step.setOutputs(new ArrayList<>(List.of(output)));
        return step;
    }

    private static WorkflowDefinition.StepDef textStep(String key, String name, String featureCode,
                                                       String systemPrompt, String promptTemplate,
                                                       WorkflowDefinition.OutputDef first,
                                                       WorkflowDefinition.OutputDef second) {
        WorkflowDefinition.StepDef step = textStep(key, name, featureCode, systemPrompt, promptTemplate, first, false);
        step.getOutputs().add(second);
        return step;
    }

    private static WorkflowDefinition.StepDef textStep(String key, String name, String featureCode,
                                                       String systemPrompt, String promptTemplate,
                                                       WorkflowDefinition.OutputDef first,
                                                       WorkflowDefinition.OutputDef second,
                                                       WorkflowDefinition.OutputDef third) {
        WorkflowDefinition.StepDef step = textStep(key, name, featureCode, systemPrompt, promptTemplate, first, false);
        step.getOutputs().add(second);
        step.getOutputs().add(third);
        return step;
    }

    private static WorkflowDefinition.StepDef imageStep(String key, String name, String dependsOn,
                                                        int count, String title) {
        WorkflowDefinition.StepDef step = new WorkflowDefinition.StepDef();
        step.setKey(key);
        step.setType("IMAGE_GENERATE");
        step.setName(name);
        step.setDependsOn(List.of(dependsOn));
        step.setFeatureCode("image:generate");
        step.setTimeoutSeconds(300);
        step.setParams(params("count", count, "title", title));
        step.setOutputs(List.of(out("urls", "image", title, true), out("url", "image", title, false)));
        return step;
    }

    private static WorkflowDefinition.StepDef auditStep(String key, String name, List<String> dependsOn, String text) {
        WorkflowDefinition.StepDef step = new WorkflowDefinition.StepDef();
        step.setKey(key);
        step.setType("AUDIT");
        step.setName(name);
        step.setDependsOn(dependsOn);
        step.setFeatureCode("audit_text");
        step.setParams(params("text", text));
        step.setOutputs(List.of(out("audit", "text", "质检结果", false)));
        return step;
    }

    private static WorkflowDefinition.StepDef publishStep(String key, String name, List<String> dependsOn,
                                                          String platform) {
        WorkflowDefinition.StepDef step = new WorkflowDefinition.StepDef();
        step.setKey(key);
        step.setType("PUBLISH");
        step.setName(name);
        step.setDependsOn(dependsOn);
        step.setOptional(true);
        step.setFeatureCode("marketing:publish");
        step.setParams(params("platform", platform));
        step.setOutputs(List.of(out("draft", "publish_draft", "发布草稿", false)));
        return step;
    }

    private static WorkflowDefinition.OutputDef out(String key, String type, String title, boolean multiple) {
        WorkflowDefinition.OutputDef o = new WorkflowDefinition.OutputDef();
        o.setKey(key);
        o.setType(type);
        o.setTitle(title);
        o.setMultiple(multiple);
        return o;
    }

    private static Map<String, Object> params(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    public static List<String> allCodes() {
        return Arrays.asList("xhs_note_pack", "douyin_product_video", "wechat_article_pack",
                "ecommerce_launch_pack", "brand_weekly_pack");
    }
}
