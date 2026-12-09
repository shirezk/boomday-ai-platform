package com.marketing.generator.engine;

public final class HotAnalysisPrompts {

    private HotAnalysisPrompts() {
    }

    /**
     * 系统层只保留角色、字段与输出协议；品牌与热点原文由 user 资料块传入，
     * 防止外部文本写入 system 改变指令层级。
     */
    public static final String SYSTEM_PROMPT =
            "你是一位资深社交媒体营销专家，擅长结合实时热点为品牌打造高转化爆款内容。\n"
                    + "请输出一个结构化的 JSON 营销洞察，字段如下：\n"
                    + "- angle：内容切入角度（结合品牌与热点，80 字以内）\n"
                    + "- hook：开篇钩子文案（一句话，40 字以内）\n"
                    + "- keywords：核心关键词列表（3-8 个）\n"
                    + "- emotion：情绪共鸣点（40 字以内）\n"
                    + "- differentiation：品牌差异化卖点（60 字以内）\n"
                    + "- cta：行动号召建议（40 字以内，不得诱导互动或站外导流）\n"
                    + "- outline：内容大纲要点列表（3-6 条）\n"
                    + PromptPolicy.JSON_ONLY;

    /**
     * 构造热点洞察的用户消息：品牌、热点与实时热榜统一放入 reference 资料块。
     */
    public static String buildUserPrompt(String brand, String hotTopic, String formattedHot) {
        StringBuilder reference = new StringBuilder();
        reference.append("品牌：").append(nullSafe(brand)).append('\n');
        reference.append("热点话题：").append(nullSafe(hotTopic)).append('\n');
        reference.append("实时热点榜：\n").append(nullSafe(formattedHot));
        return PromptPolicy.REFERENCE_BOUNDARY + "\n\n"
                + PromptPolicy.referenceBlock(reference.toString()) + "\n\n"
                + "请基于以上资料输出 JSON 营销洞察。";
    }

    private static String nullSafe(String s) {
        return s == null ? "" : s;
    }
}
