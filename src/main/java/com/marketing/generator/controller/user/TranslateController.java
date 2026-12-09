package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.common.TextChunkUtil;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TranslateRequest;
import com.marketing.generator.dto.TranslateResultVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.TaskRefundService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharsetDecoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 翻译模块控制器：提供文本翻译、语言列表、术语匹配与文档翻译能力。
 */
@Slf4j
@Tag(name = "AI 翻译")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/translate")
public class TranslateController {

    /** 翻译模块名(用于积分扣减) */
    private static final String MODULE = "translate";
    /** 文档大小上限：5MB */
    private static final long MAX_DOC_SIZE = 5L * 1024 * 1024;
    /** 单次可翻译的最大字符数：过长文档同步翻译耗时会超过网关超时，提示用户拆分 */
    private static final int MAX_TRANSLATE_CHARS = 10000;
    /** 文档分片翻译的单片字符数，控制单次调用耗时 */
    private static final int DOC_CHUNK_SIZE = 2000;
    /** 支持的文档扩展名 */
    private static final List<String> DOC_EXTENSIONS = Arrays.asList("txt", "md");

    /** 硬编码语言列表 */
    private static final List<Map<String, String>> LANGUAGES = buildLanguages();

    private final DeepSeekClient deepSeekClient;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final MembershipBenefitService membershipBenefitService;
    private final TaskRefundService taskRefundService;

    public TranslateController(DeepSeekClient deepSeekClient, PointsService pointsService,
                               FeaturePointsService featurePointsService,
                               GenTaskService genTaskService,
                               MembershipBenefitService membershipBenefitService,
                               TaskRefundService taskRefundService) {
        this.deepSeekClient = deepSeekClient;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.membershipBenefitService = membershipBenefitService;
        this.taskRefundService = taskRefundService;
    }

    private static List<Map<String, String>> buildLanguages() {
        String[][] data = {
                {"zh", "中文"},
                {"en", "英语"},
                {"ja", "日语"},
                {"ko", "韩语"},
                {"fr", "法语"},
                {"de", "德语"},
                {"es", "西班牙语"},
                {"ru", "俄语"},
                {"ar", "阿拉伯语"},
                {"pt", "葡萄牙语"}
        };
        List<Map<String, String>> list = new ArrayList<>(data.length);
        for (String[] item : data) {
            Map<String, String> lang = new HashMap<>();
            lang.put("code", item[0]);
            lang.put("name", item[1]);
            list.add(lang);
        }
        return list;
    }

    @Operation(summary = "支持语言列表", description = "返回系统支持的翻译语言列表(硬编码)")
    @GetMapping("/languages")
    public Result<List<Map<String, String>>> languages() {
        return Result.success(LANGUAGES);
    }

    @Operation(summary = "文本翻译", description = "调用 DeepSeek 完成文本翻译，可选风格与自动检测源语言")
    @PostMapping("/text")
    public Result<TranslateResultVO> translate(@RequestBody @Valid TranslateRequest request) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String text = request.getText();
        if (text == null || text.isBlank()) {
            throw new BusinessException(400, "待翻译文本不能为空");
        }
        // 文本翻译也做长度保护：超长文本走分片翻译，避免单次 JSON 输出被截断
        boolean chunked = text.length() > DOC_CHUNK_SIZE;
        if (text.length() > MAX_TRANSLATE_CHARS) {
            throw new BusinessException(400, "文本过长(最多 " + MAX_TRANSLATE_CHARS + " 字)，请拆分后重试");
        }

        String sourceLang = request.getSourceLang() == null ? "auto" : request.getSourceLang();
        String targetLang = request.getTargetLang();
        String style = request.getStyle() == null ? "formal" : request.getStyle();

        String sourceLangName = "auto".equals(sourceLang) ? "自动检测" : langName(sourceLang);
        String targetLangName = langName(targetLang);
        if (targetLangName == null) {
            throw new BusinessException(400, "不支持的目标语言: " + targetLang);
        }

        String styleDesc = styleDesc(style);

        // 构造系统提示词
        String glossary = request.getGlossary();
        String systemPrompt = "你是一个专业翻译引擎，擅长多语言互译。" +
                "请根据用户要求将文本从源语言翻译为目标语言，风格为：" + styleDesc + "。" +
                "保留 Markdown 标记、变量占位符 {{...}}、代码块与链接地址，不要翻译代码。" +
                (glossary == null || glossary.isBlank() ? "" : "术语表（优先采用）：" + glossary + "。") +
                "返回结果严格使用以下 JSON 格式(不要包含 markdown 代码块标记):\n" +
                "{\"translated\":\"主译文\",\"detected\":\"检测到的源语言代码\",\"alternatives\":[\"备选1\",\"备选2\"]}\n" +
                "如果源语言不是自动检测，detected 字段直接返回该源语言代码。alternatives 提供 2 个不同表达方式的备选译文。";

        String userPrompt = "源语言: " + sourceLangName + "(" + sourceLang + ")\n" +
                "目标语言: " + targetLangName + "(" + targetLang + ")\n" +
                "风格: " + styleDesc + "\n" +
                (glossary == null || glossary.isBlank() ? "" : "术语表: " + glossary + "\n") +
                "待翻译文本:\n" + PromptPolicy.referenceBlock(text);

        String featureCode = "translate_text";
        // 付费功能统一校验会员权益，避免只扣积分不校验权限
        membershipBenefitService.requireFeature(userId, featureCode);
        int textCost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "translate", "text_translate", featureCode, "文本翻译");
        pointsService.deduct(userId, textCost, taskId, DeepSeekClient.MODEL_FLASH,
                "文本翻译: " + sourceLangName + " -> " + targetLangName, MODULE);

        try {
            // 限制输出长度，避免长文本翻译耗时过长被网关断开（504）
            TranslateResultVO vo;
            if (chunked) {
                String plainSystem = "你是一个专业翻译引擎。请将用户提供的文本翻译为目标语言，风格为：" + styleDesc + "。"
                        + "只输出译文，不要添加说明、注释或原文对照。保留 Markdown、变量占位符 {{...}}、代码块与链接地址。"
                        + (glossary == null || glossary.isBlank() ? "" : "术语表（优先采用）：" + glossary + "。");
                String translated = translateInChunks(plainSystem, targetLangName, targetLang, styleDesc, text, glossary);
                vo = new TranslateResultVO();
                vo.setTranslatedText(translated);
                vo.setDetectedLang("auto".equals(sourceLang) ? targetLang : sourceLang);
                vo.setAlternatives(new ArrayList<>());
            } else {
                String aiResp = deepSeekClient.chatFast(systemPrompt, userPrompt, 8192);
                vo = parseTranslateResult(aiResp);
            }
            vo.setOriginalText(text);
            vo.setPointsCost(textCost);
            if (vo.getDetectedLang() == null || vo.getDetectedLang().isBlank()) {
                vo.setDetectedLang("auto".equals(sourceLang) ? targetLang : sourceLang);
            }
            genTaskService.markSuccess(taskId, GenerateResult.builder()
                    .content(vo.getTranslatedText()).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "文本翻译失败");
            throw e;
        }
    }

    @Operation(summary = "术语库匹配", description = "输入文本，返回可能匹配的术语建议(简化版)")
    @PostMapping("/glossary")
    public Result<Map<String, Object>> glossary(@RequestBody Map<String, String> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        String text = body == null ? null : body.get("text");
        if (text == null || text.isBlank()) {
            throw new BusinessException(400, "text不能为空");
        }

        String systemPrompt = "你是一个术语识别助手。请从给定文本中识别出专业术语或关键词，" +
                "并给出建议的标准译法。返回严格 JSON 格式(不要包含 markdown 代码块标记):\n" +
                "[{\"term\":\"术语\",\"suggested\":\"建议译法\",\"type\":\"类型\"}]";
        String userPrompt = "请识别以下文本中的术语:\n" + text;

        // 术语匹配不扣减积分(简化处理)
        String aiResp = deepSeekClient.chatFlash(systemPrompt, userPrompt);

        Map<String, Object> result = new HashMap<>();
        result.put("input", text);
        result.put("matches", parseGlossaryResult(aiResp));
        return Result.success(result);
    }

    @Operation(summary = "文档翻译", description = "上传 txt/md 文件并翻译为指定目标语言，返回译文")
    @PostMapping("/document")
    public Result<TranslateResultVO> translateDocument(
            @Parameter(description = "上传的文档文件(txt/md)") @RequestParam("file") MultipartFile file,
            @Parameter(description = "目标语言代码") @RequestParam("targetLang") String targetLang,
            @Parameter(description = "翻译风格(formal/colloquial/academic/literary)")
            @RequestParam(value = "style", required = false, defaultValue = "formal") String style,
            @Parameter(description = "术语表(可选)：原文=译文，多项用逗号或换行分隔")
            @RequestParam(value = "glossary", required = false) String glossary) {

        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "文档文件不能为空");
        }
        if (file.getSize() > MAX_DOC_SIZE) {
            throw new BusinessException(400, "文件大小超过限制(最大 5MB)");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException(400, "文件名无效");
        }
        String ext = resolveExt(originalName);
        if (!DOC_EXTENSIONS.contains(ext)) {
            throw new BusinessException(400, "仅支持 txt/md 格式文件");
        }
        if (targetLang == null || targetLang.isBlank() || langName(targetLang) == null) {
            throw new BusinessException(400, "不支持的目标语言: " + targetLang);
        }

        // 自动探测编码，兼容 GBK/ANSI 中文 txt，避免直接按 UTF-8 解码产生乱码
        String content;
        try {
            content = decodeText(file.getBytes());
        } catch (IOException e) {
            throw new BusinessException(500, "读取文件失败: " + e.getMessage());
        }
        if (content.isBlank()) {
            throw new BusinessException(400, "文件内容为空");
        }
        if (content.length() > MAX_TRANSLATE_CHARS) {
            throw new BusinessException(400, "文档内容过长(最多 " + MAX_TRANSLATE_CHARS + " 字)，请拆分后上传");
        }

        String targetLangName = langName(targetLang);
        String styleDesc = styleDesc(style);

        String systemPrompt = "你是一个专业文档翻译引擎。请将用户提供的文档内容翻译为目标语言，风格为：" + styleDesc + "。" +
                "保持原文的段落结构与格式，保留 Markdown、变量占位符 {{...}}、代码块与链接地址。" +
                (glossary == null || glossary.isBlank() ? "" : "术语表（优先采用）：" + glossary + "。") +
                "只返回译文内容，不要添加任何解释说明。";
        String featureCode = "translate_document";
        // 付费功能统一校验会员权益
        membershipBenefitService.requireFeature(userId, featureCode);
        int docCost = featurePointsService.getCost(featureCode);
        Long taskId = genTaskService.createTask(userId, "translate", "document_translate", featureCode, "文档翻译");
        pointsService.deduct(userId, docCost, taskId, DeepSeekClient.MODEL_FLASH,
                "文档翻译: " + originalName + " -> " + targetLangName, MODULE);

        try {
            // 长文档按段落分片翻译，避免单次调用耗时过长被网关断开（504）
            String translated = translateInChunks(systemPrompt, targetLangName, targetLang, styleDesc, content, glossary);

            TranslateResultVO vo = new TranslateResultVO();
            vo.setOriginalText(content);
            vo.setTranslatedText(translated);
            vo.setDetectedLang(targetLang);
            vo.setPointsCost(docCost);
            genTaskService.markSuccess(taskId, GenerateResult.builder().content(translated).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            refundQuietly(taskId, userId, "文档翻译失败");
            throw e;
        }
    }

    /** 任务失败退款：退款异常只记录日志，不覆盖原始业务异常 */
    private void refundQuietly(Long taskId, Long userId, String reason) {
        try {
            taskRefundService.refundTask(taskId, userId, reason);
        } catch (Exception ex) {
            log.warn("任务退款异常 taskId={}: {}", taskId, ex.getMessage());
        }
    }

    /**
     * 分片翻译文档内容：每片单独调用模型，最后按顺序拼接，避免单次请求过长。
     * 分片之间传入上一段结尾，并固定术语表与格式保护，减少术语漂移和重复开场。
     */
    private String translateInChunks(String systemPrompt, String targetLangName, String targetLang,
                                     String styleDesc, String content, String glossary) {
        List<String> chunks = TextChunkUtil.split(content, DOC_CHUNK_SIZE);
        StringBuilder translated = new StringBuilder();
        String previousTail = "";
        for (int i = 0; i < chunks.size(); i++) {
            String chunkSystem = systemPrompt + "\n当前为第 " + (i + 1) + "/" + chunks.size() + " 段。\n"
                    + "只输出该段译文，不要重复前文，不要添加标题、总结或说明。\n"
                    + "保留 Markdown 标记、变量占位符 {{...}}、代码块与链接地址，不要翻译代码。\n"
                    + (glossary == null || glossary.isBlank() ? "" : "术语表（必须一致）：" + glossary + "\n")
                    + (i > 0
                        ? "上一段结尾（仅用于衔接，不要重复输出）：" + PromptPolicy.limit(previousTail, 200) + "\n"
                        : "这是第一段，不要写开场白。\n");
            String chunkPrompt = "目标语言: " + targetLangName + "(" + targetLang + ")\n" +
                    "风格: " + styleDesc + "\n" +
                    "文档内容:\n" + PromptPolicy.referenceBlock(chunks.get(i));
            String part = deepSeekClient.chatFast(chunkSystem, chunkPrompt, 4096);
            String normalized = part == null ? "" : part.trim();
            if (i > 0) {
                translated.append("\n\n");
            }
            translated.append(normalized);
            previousTail = tail(normalized, 200);
        }
        return translated.toString();
    }

    private String tail(String text, int max) {
        if (text == null || text.length() <= max) {
            return text == null ? "" : text;
        }
        return text.substring(text.length() - max);
    }

    /** 解析翻译结果 JSON */
    private TranslateResultVO parseTranslateResult(String aiResp) {
        TranslateResultVO vo = new TranslateResultVO();
        if (aiResp == null || aiResp.isBlank()) {
            vo.setTranslatedText("");
            return vo;
        }
        String json = stripCodeFence(aiResp).trim();
        try {
            cn.hutool.json.JSONObject obj = new cn.hutool.json.JSONObject(json);
            vo.setTranslatedText(obj.getStr("translated", ""));
            vo.setDetectedLang(obj.getStr("detected", ""));
            cn.hutool.json.JSONArray arr = obj.getJSONArray("alternatives");
            if (arr != null && !arr.isEmpty()) {
                List<String> alts = new ArrayList<>(arr.size());
                for (Object o : arr) {
                    if (o != null) {
                        alts.add(o.toString());
                    }
                }
                vo.setAlternatives(alts);
            }
        } catch (Exception e) {
            // 解析失败时将原文直接作为译文返回
            log.warn("翻译结果 JSON 解析失败: {}", e.getMessage());
            vo.setTranslatedText(aiResp);
        }
        return vo;
    }

    /** 解析术语匹配结果 JSON 数组 */
    private List<Map<String, String>> parseGlossaryResult(String aiResp) {
        List<Map<String, String>> list = new ArrayList<>();
        if (aiResp == null || aiResp.isBlank()) {
            return list;
        }
        String json = stripCodeFence(aiResp).trim();
        try {
            cn.hutool.json.JSONArray arr = new cn.hutool.json.JSONArray(json);
            for (Object o : arr) {
                if (o instanceof cn.hutool.json.JSONObject obj) {
                    Map<String, String> item = new HashMap<>();
                    item.put("term", obj.getStr("term", ""));
                    item.put("suggested", obj.getStr("suggested", ""));
                    item.put("type", obj.getStr("type", ""));
                    list.add(item);
                }
            }
        } catch (Exception e) {
            log.warn("术语结果 JSON 解析失败: {}", e.getMessage());
        }
        return list;
    }

    /** 去除可能的 markdown 代码块标记 */
    private String stripCodeFence(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            int firstNewLine = t.indexOf('\n');
            if (firstNewLine > 0) {
                t = t.substring(firstNewLine + 1);
            }
            if (t.endsWith("```")) {
                t = t.substring(0, t.length() - 3);
            }
        }
        return t;
    }

    /** 根据语言代码获取语言名称 */
    private String langName(String code) {
        if (code == null) {
            return null;
        }
        for (Map<String, String> lang : LANGUAGES) {
            if (code.equalsIgnoreCase(lang.get("code"))) {
                return lang.get("name");
            }
        }
        return null;
    }

    /** 翻译风格描述 */
    private String styleDesc(String style) {
        if (style == null) {
            return "正式";
        }
        switch (style) {
            case "colloquial":
                return "口语化";
            case "academic":
                return "学术";
            case "literary":
                return "文学";
            case "formal":
            default:
                return "正式";
        }
    }

    /**
     * 文本编码探测：
     * 1) 优先使用 BOM（UTF-8 / UTF-16LE / UTF-16BE）；
     * 2) 无 BOM 时用 REPORT 模式的 UTF-8 严格解码；
     * 3) UTF-8 失败回退 GBK（兼容 ANSI 中文 txt）。
     */
    private String decodeText(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return "";
        }
        // BOM 判断
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        // 严格 UTF-8 解码，遇到非法字节抛出异常
        try {
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            CharBuffer decoded = decoder.decode(ByteBuffer.wrap(bytes));
            return decoded.toString();
        } catch (CharacterCodingException e) {
            // 非法 UTF-8 视为 GBK/ANSI
            Charset gbk;
            try {
                gbk = Charset.forName("GBK");
            } catch (Exception ignore) {
                gbk = StandardCharsets.ISO_8859_1;
            }
            return new String(bytes, gbk);
        }
    }

    /** 解析文件扩展名(不含点，小写) */
    private String resolveExt(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot >= filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase();
    }
}
