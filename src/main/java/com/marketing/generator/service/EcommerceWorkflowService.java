package com.marketing.generator.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.EcommerceWorkflowDTO.AplusDetailRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.AiWriteSellingPointsRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ChangeBgRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageModule;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.HitReplicaRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.MultiViewRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ProductSetRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ShotResult;
import com.marketing.generator.dto.EcommerceWorkflowDTO.StyleAnalysisResult;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WearingRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WhiteBgRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WorkflowResponse;
import com.marketing.generator.dto.GenerateRequest;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.engine.PromptPolicy;
import com.marketing.generator.engine.XiaohongshuImageFlow;
import com.marketing.generator.integration.DeepSeekClient;
import com.marketing.generator.mapper.GenTaskResultMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;

@Service
public class EcommerceWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(EcommerceWorkflowService.class);

    // 任务类型常量
    public static final String TASK_TYPE_PRODUCT_SET = "ecommerce_product_set";
    public static final String TASK_TYPE_APLUS_DETAIL = "ecommerce_aplus_detail";
    public static final String TASK_TYPE_WEARING = "ecommerce_wearing";
    public static final String TASK_TYPE_HIT_REPLICA = "ecommerce_hit_replica";
    public static final String TASK_TYPE_DETAIL_PAGE = "ecommerce_detail_page";
    public static final String TASK_TYPE_CHANGE_BG = "ecommerce_change_bg";
    public static final String TASK_TYPE_WHITE_BG = "ecommerce_white_bg";
    public static final String TASK_TYPE_MULTI_VIEW = "ecommerce_multi_view";

    // 子任务类型常量
    private static final String SUB_TYPE_IMAGE_MAIN = "ecommerce_image_main";
    private static final String SUB_TYPE_IMAGE_WHITE_BG = "ecommerce_image_white_bg";
    private static final String SUB_TYPE_IMAGE_SCENE = "ecommerce_image_scene";
    private static final String SUB_TYPE_IMAGE_DETAIL = "ecommerce_image_detail";
    private static final String SUB_TYPE_IMAGE_SELLING_POINT = "ecommerce_image_selling_point";
    private static final String SUB_TYPE_APLUS_MODULE = "ecommerce_aplus_module";
    private static final String SUB_TYPE_WEARING_IMAGE = "ecommerce_wearing_image";
    private static final String SUB_TYPE_REPLICA_IMAGE = "ecommerce_replica_image";
    private static final String SUB_TYPE_DETAIL_MODULE = "ecommerce_detail_module";
    private static final String SUB_TYPE_CHANGE_BG_IMAGE = "ecommerce_change_bg_image";
    private static final String SUB_TYPE_WHITE_BG_IMAGE = "ecommerce_white_bg_image";
    private static final String SUB_TYPE_MULTI_VIEW_IMAGE = "ecommerce_multi_view_image";

    // 详情页单次总张数上限(模块张数 x 风格数)
    private static final int DETAIL_PAGE_MAX_IMAGES = 12;
    private static final int DETAIL_PAGE_MAX_STYLES = 3;

    private static final String MODULE = "ecommerce";
    private static final String PLATFORM = "电商详情页";

    // 商品套图7张固定结构
    private static final String[][] PRODUCT_SET_SHOTS = {
            {"main", SUB_TYPE_IMAGE_MAIN, "商品主图",
                    "professional e-commerce product main image, front view, clean background, studio lighting, high detail, 4k"},
            {"white_bg", SUB_TYPE_IMAGE_WHITE_BG, "白底图",
                    "product on pure white background, centered composition, soft natural shadow, even lighting, e-commerce standard"},
            {"scene_1", SUB_TYPE_IMAGE_SCENE, "场景图1",
                    "product in real-life usage scene, lifestyle setting, natural lighting, aesthetic composition"},
            {"scene_2", SUB_TYPE_IMAGE_SCENE, "场景图2",
                    "product in alternative lifestyle scene, different environment, warm atmosphere, lifestyle photography"},
            {"detail_1", SUB_TYPE_IMAGE_DETAIL, "细节图1",
                    "extreme close-up of product material and texture, macro photography, showing craftsmanship detail"},
            {"detail_2", SUB_TYPE_IMAGE_DETAIL, "细节图2",
                    "close-up of product functional feature, showing usage detail, professional product photography"},
            {"selling_point", SUB_TYPE_IMAGE_SELLING_POINT, "卖点图",
                    "product selling point infographic style image, clean layout, visual highlight of key features"}
    };

    // A+详情模块定义
    private static final Map<String, String[]> APLUS_MODULE_DEFS = new LinkedHashMap<>();

    static {
        APLUS_MODULE_DEFS.put("brand_story", new String[]{"品牌故事模块",
                "brand story visual module, lifestyle brand imagery, emotional connection, premium aesthetic"});
        APLUS_MODULE_DEFS.put("scene_application", new String[]{"场景应用模块",
                "product scene application module, multiple usage scenarios, lifestyle context showcase"});
        APLUS_MODULE_DEFS.put("comparison", new String[]{"对比图模块",
                "product comparison module, before and after, feature comparison visual layout"});
        APLUS_MODULE_DEFS.put("feature_analysis", new String[]{"功能解析模块",
                "product feature analysis module, technical breakdown, exploded view style, function highlight"});
    }

    // 电商详情页模块字典: key -> {中文名, 英文默认提示词}
    private static final Map<String, String[]> DETAIL_PAGE_MODULES = new LinkedHashMap<>();

    static {
        DETAIL_PAGE_MODULES.put("hero_main", new String[]{"首屏主视觉",
                "premium e-commerce hero image, product clearly visible, core value emphasized, clean composition, studio lighting"});
        DETAIL_PAGE_MODULES.put("selling_point", new String[]{"核心卖点图",
                "product selling point visual, key features highlighted, clean layout, high conversion e-commerce style"});
        DETAIL_PAGE_MODULES.put("usage_scene", new String[]{"使用场景图",
                "product being used in a real-life scene, natural interaction, lifestyle photography, authentic atmosphere"});
        DETAIL_PAGE_MODULES.put("multi_angle", new String[]{"多角度图",
                "product shown from multiple angles, front and side view, clean background, professional product photography"});
        DETAIL_PAGE_MODULES.put("ambience", new String[]{"场景氛围图",
                "lifestyle ambience scene with product clearly visible, warm mood, soft lighting, aesthetic composition"});
        DETAIL_PAGE_MODULES.put("detail", new String[]{"商品细节图",
                "extreme close-up of product material and craftsmanship, macro photography, high texture detail"});
        DETAIL_PAGE_MODULES.put("brand_story", new String[]{"品牌故事图",
                "brand story visual, emotional brand imagery, premium aesthetic, lifestyle context"});
        DETAIL_PAGE_MODULES.put("size", new String[]{"尺寸/容量/尺码图",
                "product size and specification visual, measurement layout, clean infographic style"});
        DETAIL_PAGE_MODULES.put("comparison", new String[]{"效果对比图",
                "before and after comparison visual, clear contrast layout, product benefit demonstration"});
        DETAIL_PAGE_MODULES.put("spec_table", new String[]{"详细规格/参数表",
                "detailed product specification table visual, clean layout, readable data presentation"});
        DETAIL_PAGE_MODULES.put("craft", new String[]{"工艺制作图",
                "product craftsmanship process visual, workshop detail, material and technique showcase"});
        DETAIL_PAGE_MODULES.put("accessories", new String[]{"配件/赠品图",
                "product with all accessories and gifts, complete package layout, clean flat lay"});
        DETAIL_PAGE_MODULES.put("series", new String[]{"系列展示图",
                "product series display, multiple colors and SKUs, coordinated layout, brand consistency"});
        DETAIL_PAGE_MODULES.put("ingredients", new String[]{"商品成分图",
                "product ingredients and material composition visual, clean scientific layout"});
        DETAIL_PAGE_MODULES.put("after_sales", new String[]{"售后保障图",
                "after-sales service guarantee visual, warranty and return policy, trustworthy layout"});
        DETAIL_PAGE_MODULES.put("usage_tips", new String[]{"使用建议图",
                "product usage tips visual, clear instructions, friendly layout"});
        DETAIL_PAGE_MODULES.put("structure", new String[]{"结构剖析图",
                "product structure analysis, exploded view with callout lines, technical illustration style"});
        DETAIL_PAGE_MODULES.put("reviews", new String[]{"用户评价图",
                "customer review showcase layout, rating stars and feedback cards, no fabricated claims"});
        DETAIL_PAGE_MODULES.put("ranking", new String[]{"数据/榜单图",
                "product ranking and data visual, neutral presentation, only real data style"});
        DETAIL_PAGE_MODULES.put("steps", new String[]{"使用步骤图",
                "product usage steps visual, 1-2-3-4 flow, clear sequential layout"});
        DETAIL_PAGE_MODULES.put("pain_points", new String[]{"痛点场景图",
                "numbered pain point and solution visual, problem-solution layout, clear contrast"});
        DETAIL_PAGE_MODULES.put("fashion", new String[]{"时尚大片图",
                "fashion editorial photography, model with product, magazine cover style, premium lighting"});
        DETAIL_PAGE_MODULES.put("purchase_notes", new String[]{"购买须知",
                "purchase notes visual, shipping and return information, clean informative layout"});
        DETAIL_PAGE_MODULES.put("honors", new String[]{"资质荣誉模块",
                "brand honors and awards visual, certificate layout, premium trustworthy aesthetic"});
        DETAIL_PAGE_MODULES.put("quality", new String[]{"品质保障模块",
                "quality assurance visual, inspection and quality commitment, trustworthy clean layout"});
    }

    // 详情页整体风格库: key -> {风格编码, 名称, 英文风格片段}
    private static final Map<String, String[]> DETAIL_PAGE_STYLES = new LinkedHashMap<>();

    static {
        DETAIL_PAGE_STYLES.put("minimal", new String[]{"minimal", "极简白底",
                "minimal clean style, white background, soft shadow, lots of negative space"});
        DETAIL_PAGE_STYLES.put("premium", new String[]{"premium", "高级质感",
                "premium luxury style, dark elegant background, dramatic lighting, refined texture"});
        DETAIL_PAGE_STYLES.put("natural", new String[]{"natural", "自然清新",
                "fresh natural style, bright daylight, green plants, airy atmosphere"});
        DETAIL_PAGE_STYLES.put("warm_home", new String[]{"warm_home", "温馨家居",
                "warm home style, wooden textures, cozy soft lighting, lived-in ambience"});
        DETAIL_PAGE_STYLES.put("tech", new String[]{"tech", "科技未来",
                "futuristic tech style, cool blue tones, clean geometric background, studio lighting"});
        DETAIL_PAGE_STYLES.put("festive", new String[]{"festive", "节日促销",
                "festive promotional style, red and gold accents, celebratory atmosphere"});
        DETAIL_PAGE_STYLES.put("fashion", new String[]{"fashion", "时尚杂志",
                "fashion magazine style, editorial composition, bold color contrast, premium lighting"});
        DETAIL_PAGE_STYLES.put("outdoor", new String[]{"outdoor", "户外生活",
                "outdoor lifestyle style, natural sunlight, scenic background, dynamic composition"});
    }

    // 商品换背景预设场景: key -> {名称, 英文场景提示词}
    private static final Map<String, String[]> CHANGE_BG_SCENES = new LinkedHashMap<>();

    static {
        CHANGE_BG_SCENES.put("solid", new String[]{"纯色背景", "clean solid color background, seamless studio backdrop, soft shadow"});
        CHANGE_BG_SCENES.put("home", new String[]{"家居场景", "modern home interior, wooden table, cozy natural light, lifestyle setting"});
        CHANGE_BG_SCENES.put("outdoor", new String[]{"户外自然", "outdoor natural scene, greenery and sunlight, fresh air atmosphere"});
        CHANGE_BG_SCENES.put("kitchen", new String[]{"厨房场景", "bright modern kitchen counter, clean appliances, warm daylight"});
        CHANGE_BG_SCENES.put("office", new String[]{"办公桌面", "minimal office desk, laptop and stationery, soft window light"});
        CHANGE_BG_SCENES.put("festival", new String[]{"节日氛围", "festive holiday atmosphere, warm lights, red and gold decorations"});
        CHANGE_BG_SCENES.put("studio", new String[]{"影棚光影", "professional photo studio, seamless backdrop, dramatic softbox lighting"});
    }

    // 商品多视角固定机位: key -> {名称, 英文视角提示词}
    private static final Map<String, String[]> MULTI_VIEW_ANGLES = new LinkedHashMap<>();

    static {
        MULTI_VIEW_ANGLES.put("front", new String[]{"正面", "front view of the product, eye level, centered composition, studio lighting"});
        MULTI_VIEW_ANGLES.put("back", new String[]{"背面", "back view of the product, eye level, centered composition, studio lighting"});
        MULTI_VIEW_ANGLES.put("left", new String[]{"左侧", "left side view of the product, 90 degree angle, centered composition"});
        MULTI_VIEW_ANGLES.put("right", new String[]{"右侧", "right side view of the product, 90 degree angle, centered composition"});
        MULTI_VIEW_ANGLES.put("top", new String[]{"顶部俯视", "top-down view of the product, flat lay composition, even lighting"});
        MULTI_VIEW_ANGLES.put("angle45", new String[]{"45°俯视", "45 degree high angle view of the product, three-quarter perspective"});
        MULTI_VIEW_ANGLES.put("low45", new String[]{"45°仰视", "45 degree low angle view of the product, heroic perspective"});
        MULTI_VIEW_ANGLES.put("detail", new String[]{"局部细节", "extreme close-up detail view of the product, macro texture and craftsmanship"});
    }

    // LLM系统提示词
    private static final String PRODUCT_SET_LLM_SYSTEM =
            "你是一名电商商品摄影专家。根据商品视觉摘要、商品信息与卖点，生成7张标准商品套图的英文生图提示词。\n" +
            "每张提示词必须包含：商品主体与关键外观、场景、构图、光影、风格、画质；必须保持商品颜色/形状/包装不变。\n" +
            "画面中不要出现文字、字幕、水印、logo 或二维码。\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "JSON字段：shots 数组，固定 7 个元素，每个包含：\n" +
            "- shotId: main/white_bg/scene_1/scene_2/detail_1/detail_2/selling_point\n" +
            "- prompt: 详细的英文生图提示词，描述画面、光影、构图、风格\n";

    private static final String APLUS_LLM_SYSTEM =
            "你是一名亚马逊A+详情页内容专家。根据商品信息生成指定模块的文案和英文生图提示词。\n" +
            "每个模块文案不超过200字，图片提示词不超过300字符；不得编造参数、材质或功效。\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "JSON字段：modules数组，每个元素包含：\n" +
            "- type: 模块类型(brand_story/scene_application/comparison/feature_analysis)\n" +
            "- title: 模块标题(中文，20字以内)\n" +
            "- content: 模块文案(中文，200字以内)\n" +
            "- imagePrompt: 详细的英文生图提示词（画面不出现文字/水印）\n";

    private static final String WEARING_LLM_SYSTEM =
            "你是一名时尚摄影专家。根据商品类型和模特特征,生成4张模特穿戴图的英文生图提示词。\n" +
            "四张图必须使用同一模特：同一性别、年龄、发型、肤色与服装，仅改变场景、姿势与镜头角度。\n" +
            "画面中不要出现文字、字幕、水印或 logo。\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "JSON字段：shots数组，4个元素，每个包含：\n" +
            "- shotId: wearing_1/wearing_2/wearing_3/wearing_4\n" +
            "- prompt: 详细的英文生图提示词,包含模特特征、商品穿戴、场景、角度、光影\n";

    private static final String REPLICA_LLM_SYSTEM =
            "你是一名视觉风格分析师。先分析爆款参考图的视觉风格特征，再基于商品图生成4张同风格复刻图的英文生图提示词。\n" +
            "风格分析只描述可观察的光影、构图、色调、装饰与文案特征，不复制参考图中的品牌或文案内容。\n" +
            "画面中不要出现文字、字幕、水印或 logo。\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "JSON字段：\n" +
            "- styleAnalysis: 风格特征分析对象,包含：\n" +
            "  * lightingTags: 光影特征标签数组\n" +
            "  * compositionTags: 构图特征标签数组\n" +
            "  * colorTags: 色调特征标签数组\n" +
            "  * decorationTags: 装饰元素标签数组\n" +
            "  * copyTags: 文案特征标签数组\n" +
            "  * summary: 风格总结(中文)\n" +
            "- shots: 4个元素数组,每个包含：\n" +
            "  * shotId: replica_1/replica_2/replica_3/replica_4\n" +
            "  * prompt: 详细的英文生图提示词,融合风格特征与商品元素\n";

    private static final String DETAIL_PAGE_LLM_SYSTEM =
            "你是一名电商详情页策划与视觉导演。根据商品视觉摘要、商品信息、模块清单、设计额外要求和整体风格," +
            "输出整套详情页的模块大纲与英文生图提示词。\n" +
            "每个模块文案不超过200字；每个图片提示词不超过300字符；不得编造商品参数或功效。\n" +
            "画面中默认不要出现文字、字幕、水印或 logo。\n" +
            PromptPolicy.COMPLIANCE + "\n" +
            PromptPolicy.JSON_ONLY + "\n" +
            "JSON字段：modules数组，每个元素包含：\n" +
            "- type: 模块类型(必须与输入模块清单一致)\n" +
            "- title: 模块标题(中文,20字以内)\n" +
            "- content: 模块文案(中文,200字以内)\n" +
            "- imagePrompts: 英文生图提示词数组,数量必须等于该模块要求张数,描述画面、构图、光影、风格\n";

    private static final String AI_WRITE_SELLING_POINTS_SYSTEM =
            "你是一名电商文案专家。根据商品视觉摘要、商品名称与用户提供的卖点,生成可核对的商品卖点文案。\n" +
            "要求：\n" +
            "1. 输出3-5条卖点，每条不超过50字，用换行分隔。\n" +
            "2. 每条卖点必须能被商品图或输入信息验证，不得编造材质、参数、销量、认证或功效。\n" +
            "3. 找不到的信息不要写，可以写「以实物为准」。\n" +
            "4. 直接输出卖点文本，禁止输出 JSON、代码块或解释性文字。\n" +
            PromptPolicy.COMPLIANCE + "\n";

    private final SysLlmModelMapper sysLlmModelMapper;
    private final LlmDispatchService llmDispatchService;
    private final ImageDispatchService imageDispatchService;
    private final GenTaskService genTaskService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskResultMapper genTaskResultMapper;
    private final DeepSeekClient deepSeekClient;
    private final Executor taskExecutor;

    /** 视觉模型编码：配置后先把商品图转成视觉摘要，再注入卖点与生图提示词 */
    @Value("${app.llm.vision-model:}")
    private String visionModel;

    public EcommerceWorkflowService(SysLlmModelMapper sysLlmModelMapper,
                                     LlmDispatchService llmDispatchService,
                                     ImageDispatchService imageDispatchService,
                                     GenTaskService genTaskService,
                                     FeaturePointsService featurePointsService,
                                     GenTaskResultMapper genTaskResultMapper,
                                     DeepSeekClient deepSeekClient,
                                     @Qualifier("videoTaskExecutor") Executor taskExecutor) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmDispatchService = llmDispatchService;
        this.imageDispatchService = imageDispatchService;
        this.genTaskService = genTaskService;
        this.featurePointsService = featurePointsService;
        this.genTaskResultMapper = genTaskResultMapper;
        this.deepSeekClient = deepSeekClient;
        this.taskExecutor = taskExecutor;
    }

    // ============ 商品套图 ============

    public Long submitProductSet(Long userId, ProductSetRequest request) {
        validateProductSetRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_PRODUCT_SET, request.getLlmModelCode(),
                buildProductSetSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeProductSet(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeProductSet(Long userId, Long parentTaskId, ProductSetRequest request) {
        String aspectRatio = (request.getAspectRatio() == null || request.getAspectRatio().isBlank())
                ? "1:1" : request.getAspectRatio();
        String referenceImage = pickFirstImage(request.getImages());
        String imageModelCode = request.getImageModelCode();

        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行商品套图生成, parentTaskId={}, 平台={}", parentTaskId, request.getTargetPlatform());

            // 1. 使用LLM生成7张图的提示词(可选)
            Map<String, String> promptMap = new LinkedHashMap<>();
            for (String[] shotDef : PRODUCT_SET_SHOTS) {
                promptMap.put(shotDef[0], shotDef[3]);
            }
            if (request.getLlmModelCode() != null && !request.getLlmModelCode().isBlank()) {
                try {
                    String visualSummary = buildVisualSummary(request.getImages());
                    String userPrompt = buildProductSetLlmUserPrompt(request, aspectRatio, visualSummary);
                    String raw = llmDispatchService.chat(request.getLlmModelCode(), PRODUCT_SET_LLM_SYSTEM, userPrompt);
                    String cleanJson = cleanJsonResponse(raw);
                    if (cleanJson != null && cleanJson.startsWith("{")) {
                        JSONObject obj = JSONUtil.parseObj(cleanJson);
                        JSONArray arr = obj.getJSONArray("shots");
                        if (arr != null) {
                            for (int i = 0; i < arr.size(); i++) {
                                JSONObject shot = arr.getJSONObject(i);
                                String shotId = shot.getStr("shotId");
                                String prompt = shot.getStr("prompt");
                                if (shotId != null && prompt != null && !prompt.isBlank()) {
                                    promptMap.put(shotId, prompt);
                                }
                            }
                        }
                    } else {
                        log.warn("LLM未返回有效JSON,使用默认提示词, raw={}", raw);
                    }
                } catch (Exception e) {
                    log.warn("LLM生成提示词失败,使用默认提示词: {}", e.getMessage());
                }
            }

            // 2. 循环生成7张图
            for (String[] shotDef : PRODUCT_SET_SHOTS) {
                String shotId = shotDef[0];
                String subTaskType = shotDef[1];
                String title = shotDef[2];
                String prompt = promptMap.getOrDefault(shotId, shotDef[3]);

                ShotResult shot = new ShotResult();
                shot.setShotId(shotId);
                shot.setType(shotId);
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage, imageModelCode, shotId);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, subTaskType, PLATFORM,
                        parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
            }

            // 3. 父任务标记成功
            WorkflowResponse response = new WorkflowResponse();
            response.setTaskId(parentTaskId);
            response.setTaskType(TASK_TYPE_PRODUCT_SET);
            response.setStatus("done");
            response.setShots(shots);
            genTaskService.markSuccess(parentTaskId,
                    GenerateResult.builder().content(JSONUtil.toJsonStr(response)).build());
            log.info("商品套图生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("商品套图生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    private String buildProductSetLlmUserPrompt(ProductSetRequest request, String aspectRatio,
                                                String visualSummary) {
        StringBuilder sb = new StringBuilder();
        sb.append("商品图片数量: ").append(request.getImages() == null ? 0 : request.getImages().size()).append("\n");
        if (hasText(request.getProductName())) {
            sb.append("商品名称: ").append(request.getProductName()).append("\n");
        }
        if (hasText(request.getProductAttributes())) {
            sb.append("已知商品属性: ").append(request.getProductAttributes()).append("\n");
        }
        sb.append("商品视觉摘要: ").append(hasText(visualSummary) ? visualSummary : "未提供（不得编造商品外观）").append("\n");
        sb.append("目标比例: ").append(aspectRatio).append("\n");
        if (request.getTargetPlatform() != null) {
            sb.append("目标平台: ").append(request.getTargetPlatform()).append("\n");
        }
        if (request.getTargetMarket() != null) {
            sb.append("目标市场: ").append(request.getTargetMarket()).append("\n");
        }
        if (request.getLanguage() != null) {
            sb.append("输出语言: ").append(request.getLanguage()).append("\n");
        }
        if (request.getSellingPoints() != null && !request.getSellingPoints().isBlank()) {
            sb.append("商品卖点: ").append(request.getSellingPoints()).append("\n");
        }
        sb.append("请生成7张标准套图的英文生图提示词。\n");
        return sb.toString();
    }

    // ============ A+详情 ============

    public Long submitAplusDetail(Long userId, AplusDetailRequest request) {
        validateAplusRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_APLUS_DETAIL, request.getLlmModelCode(),
                buildAplusSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeAplusDetail(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeAplusDetail(Long userId, Long parentTaskId, AplusDetailRequest request) {
        String aspectRatio = "16:9";
        String referenceImage = pickFirstImage(request.getImages());
        String imageModelCode = request.getImageModelCode();
        List<String> modules = request.getModules();
        if (modules == null || modules.isEmpty()) {
            modules = new ArrayList<>(APLUS_MODULE_DEFS.keySet());
        }

        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行A+详情生成, parentTaskId={}, 模块={}", parentTaskId, modules);

            // 1. 使用LLM生成每个模块的文案和图片提示词
            Map<String, JSONObject> moduleContentMap = new LinkedHashMap<>();
            if (request.getLlmModelCode() != null && !request.getLlmModelCode().isBlank()) {
                try {
                    String userPrompt = buildAplusLlmUserPrompt(request, modules);
                    String raw = llmDispatchService.chat(request.getLlmModelCode(), APLUS_LLM_SYSTEM, userPrompt);
                    String cleanJson = cleanJsonResponse(raw);
                    if (cleanJson != null && cleanJson.startsWith("{")) {
                        JSONObject obj = JSONUtil.parseObj(cleanJson);
                        JSONArray arr = obj.getJSONArray("modules");
                        if (arr != null) {
                            for (int i = 0; i < arr.size(); i++) {
                                JSONObject mod = arr.getJSONObject(i);
                                String type = mod.getStr("type");
                                if (type != null) {
                                    moduleContentMap.put(type, mod);
                                }
                            }
                        }
                    } else {
                        log.warn("LLM未返回有效JSON,使用默认文案, raw={}", raw);
                    }
                } catch (Exception e) {
                    log.warn("LLM生成A+模块内容失败,使用默认文案: {}", e.getMessage());
                }
            }

            // 2. 循环生成每个模块
            for (String moduleType : modules) {
                String[] def = APLUS_MODULE_DEFS.get(moduleType);
                if (def == null) {
                    log.warn("未知模块类型: {}", moduleType);
                    continue;
                }
                String title = def[0];
                String defaultPrompt = def[1];

                JSONObject llmContent = moduleContentMap.get(moduleType);
                String content = llmContent != null ? llmContent.getStr("content", "") : "";
                String imagePrompt = llmContent != null ? llmContent.getStr("imagePrompt", defaultPrompt) : defaultPrompt;
                if (imagePrompt == null || imagePrompt.isBlank()) {
                    imagePrompt = defaultPrompt;
                }
                String llmTitle = llmContent != null ? llmContent.getStr("title", title) : title;

                ShotResult shot = new ShotResult();
                shot.setShotId(moduleType);
                shot.setType("module");
                shot.setTitle(llmTitle);
                shot.setContent(content);
                shot.setStatus("generating");
                shots.add(shot);

                JSONObject extra = new JSONObject();
                extra.set("copy", content == null ? "" : content);
                String desc = buildSubTaskMetaJson(llmTitle, imagePrompt, aspectRatio, referenceImage,
                        imageModelCode, moduleType, extra);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_APLUS_MODULE, PLATFORM,
                        parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, imagePrompt, aspectRatio, referenceImage, shot);
            }

            WorkflowResponse response = new WorkflowResponse();
            response.setTaskId(parentTaskId);
            response.setTaskType(TASK_TYPE_APLUS_DETAIL);
            response.setStatus("done");
            response.setShots(shots);
            genTaskService.markSuccess(parentTaskId,
                    GenerateResult.builder().content(JSONUtil.toJsonStr(response)).build());
            log.info("A+详情生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("A+详情生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    private String buildAplusLlmUserPrompt(AplusDetailRequest request, List<String> modules) {
        StringBuilder sb = new StringBuilder();
        String visualSummary = buildVisualSummary(request.getImages());
        sb.append("商品视觉摘要: ")
                .append(hasText(visualSummary) ? visualSummary : "未提供（不得编造商品外观、材质与参数）")
                .append("\n");
        if (request.getTitle() != null) {
            sb.append("商品标题: ").append(request.getTitle()).append("\n");
        }
        if (request.getBrand() != null) {
            sb.append("品牌: ").append(request.getBrand()).append("\n");
        }
        if (request.getSellingPoints() != null) {
            sb.append("商品卖点: ").append(request.getSellingPoints()).append("\n");
        }
        sb.append("需要生成的模块: ").append(String.join(",", modules)).append("\n");
        sb.append("请为每个模块生成文案和英文生图提示词。\n");
        return sb.toString();
    }

    // ============ 服饰穿搭 ============

    public Long submitWearing(Long userId, WearingRequest request) {
        validateWearingRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_WEARING, request.getLlmModelCode(),
                buildWearingSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeWearing(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeWearing(Long userId, Long parentTaskId, WearingRequest request) {
        String aspectRatio = "3:4";
        String referenceImage = pickFirstImage(request.getImages());
        String imageModelCode = request.getImageModelCode();

        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行服饰穿搭生成, parentTaskId={}, 商品类型={}", parentTaskId, request.getProductType());

            // 1. 使用LLM生成4张穿戴图提示词
            List<String> prompts = new ArrayList<>();
            String[] defaultPrompts = {
                    "full body shot of model wearing the product, front view, studio lighting, fashion photography",
                    "side angle shot of model wearing the product, three-quarter view, natural lighting",
                    "back view of model wearing the product, lifestyle setting, soft lighting",
                    "close-up detail shot of model wearing the product, focus on product, professional photography"
            };
            for (String p : defaultPrompts) {
                prompts.add(p);
            }
            if (request.getLlmModelCode() != null && !request.getLlmModelCode().isBlank()) {
                try {
                    String userPrompt = buildWearingLlmUserPrompt(request);
                    String raw = llmDispatchService.chat(request.getLlmModelCode(), WEARING_LLM_SYSTEM, userPrompt);
                    String cleanJson = cleanJsonResponse(raw);
                    if (cleanJson != null && cleanJson.startsWith("{")) {
                        JSONObject obj = JSONUtil.parseObj(cleanJson);
                        JSONArray arr = obj.getJSONArray("shots");
                        if (arr != null && arr.size() == 4) {
                            prompts.clear();
                            for (int i = 0; i < 4; i++) {
                                JSONObject shot = arr.getJSONObject(i);
                                String prompt = shot.getStr("prompt");
                                prompts.add(prompt != null && !prompt.isBlank() ? prompt : defaultPrompts[i]);
                            }
                        }
                    } else {
                        log.warn("LLM未返回有效JSON,使用默认提示词, raw={}", raw);
                    }
                } catch (Exception e) {
                    log.warn("LLM生成穿戴图提示词失败,使用默认提示词: {}", e.getMessage());
                }
            }

            // 2. 循环生成4张穿戴图
            String[] angles = {"正面全身", "侧面半身", "背面全身", "细节特写"};
            for (int i = 0; i < 4; i++) {
                String shotId = "wearing_" + (i + 1);
                String title = "穿戴图" + (i + 1) + " - " + angles[i];
                String prompt = prompts.get(i);

                ShotResult shot = new ShotResult();
                shot.setShotId(shotId);
                shot.setType("wearing");
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage,
                        imageModelCode, shotId);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_WEARING_IMAGE, PLATFORM,
                        parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
            }

            WorkflowResponse response = new WorkflowResponse();
            response.setTaskId(parentTaskId);
            response.setTaskType(TASK_TYPE_WEARING);
            response.setStatus("done");
            response.setShots(shots);
            genTaskService.markSuccess(parentTaskId,
                    GenerateResult.builder().content(JSONUtil.toJsonStr(response)).build());
            log.info("服饰穿搭生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("服饰穿搭生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    private String buildWearingLlmUserPrompt(WearingRequest request) {
        StringBuilder sb = new StringBuilder();
        if (request.getProductType() != null) {
            sb.append("商品类型: ").append(request.getProductType()).append("\n");
        }
        if (request.getModelGender() != null) {
            sb.append("模特性别: ").append(request.getModelGender()).append("\n");
        }
        if (request.getModelAge() != null) {
            sb.append("年龄段: ").append(request.getModelAge()).append("\n");
        }
        if (request.getModelHair() != null) {
            sb.append("发型: ").append(request.getModelHair()).append("\n");
        }
        if (request.getModelSkin() != null) {
            sb.append("肤色: ").append(request.getModelSkin()).append("\n");
        }
        if (request.getScene() != null) {
            sb.append("场景: ").append(request.getScene()).append("\n");
        }
        sb.append("请生成4张不同角度的模特穿戴图英文生图提示词。\n");
        return sb.toString();
    }

    // ============ 爆款图复刻 ============

    public Long submitHitReplica(Long userId, HitReplicaRequest request) {
        validateHitReplicaRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_HIT_REPLICA, request.getLlmModelCode(),
                buildHitReplicaSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeHitReplica(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeHitReplica(Long userId, Long parentTaskId, HitReplicaRequest request) {
        String aspectRatio = "1:1";
        String referenceImage = request.getProductImage();
        String imageModelCode = request.getImageModelCode();

        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行爆款图复刻, parentTaskId={}", parentTaskId);

            // 1. 使用LLM提取风格特征并生成4张复刻图提示词
            StyleAnalysisResult styleAnalysis = new StyleAnalysisResult();
            styleAnalysis.setLightingTags(Collections.emptyList());
            styleAnalysis.setCompositionTags(Collections.emptyList());
            styleAnalysis.setColorTags(Collections.emptyList());
            styleAnalysis.setDecorationTags(Collections.emptyList());
            styleAnalysis.setCopyTags(Collections.emptyList());
            styleAnalysis.setSummary("");

            List<String> prompts = new ArrayList<>();
            String[] defaultPrompts = {
                    "product image replicating reference style, same lighting and composition, premium aesthetic",
                    "product image with reference color palette and mood, professional photography",
                    "product image with reference decorative elements, lifestyle composition",
                    "product image with reference visual tone, marketing photography style"
            };
            for (String p : defaultPrompts) {
                prompts.add(p);
            }

            if (request.getLlmModelCode() != null && !request.getLlmModelCode().isBlank()) {
                try {
                    String userPrompt = buildReplicaLlmUserPrompt(request);
                    String raw = llmDispatchService.chat(request.getLlmModelCode(), REPLICA_LLM_SYSTEM, userPrompt);
                    String cleanJson = cleanJsonResponse(raw);
                    if (cleanJson != null && cleanJson.startsWith("{")) {
                        JSONObject obj = JSONUtil.parseObj(cleanJson);
                        JSONObject styleObj = obj.getJSONObject("styleAnalysis");
                        if (styleObj != null) {
                            styleAnalysis.setLightingTags(toStringList(styleObj.getJSONArray("lightingTags")));
                            styleAnalysis.setCompositionTags(toStringList(styleObj.getJSONArray("compositionTags")));
                            styleAnalysis.setColorTags(toStringList(styleObj.getJSONArray("colorTags")));
                            styleAnalysis.setDecorationTags(toStringList(styleObj.getJSONArray("decorationTags")));
                            styleAnalysis.setCopyTags(toStringList(styleObj.getJSONArray("copyTags")));
                            styleAnalysis.setSummary(styleObj.getStr("summary", ""));
                        }
                        JSONArray arr = obj.getJSONArray("shots");
                        if (arr != null && arr.size() == 4) {
                            prompts.clear();
                            for (int i = 0; i < 4; i++) {
                                JSONObject shot = arr.getJSONObject(i);
                                String prompt = shot.getStr("prompt");
                                prompts.add(prompt != null && !prompt.isBlank() ? prompt : defaultPrompts[i]);
                            }
                        }
                    } else {
                        log.warn("LLM未返回有效JSON,使用默认提示词, raw={}", raw);
                        throw new BusinessException(400, "内容可能涉及违规,LLM拒绝生成");
                    }
                } catch (BusinessException e) {
                    throw e;
                } catch (Exception e) {
                    log.warn("LLM风格分析失败,使用默认提示词: {}", e.getMessage());
                }
            }

            // 2. 循环生成4张复刻图
            String[] titles = {"复刻图1 - 光影复刻", "复刻图2 - 色调复刻", "复刻图3 - 构图复刻", "复刻图4 - 综合复刻"};
            for (int i = 0; i < 4; i++) {
                String shotId = "replica_" + (i + 1);
                String title = titles[i];
                String prompt = prompts.get(i);

                ShotResult shot = new ShotResult();
                shot.setShotId(shotId);
                shot.setType("replica");
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage,
                        imageModelCode, shotId);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_REPLICA_IMAGE, PLATFORM,
                        parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
            }

            // 3. 父任务标记成功,包含风格分析结果
            WorkflowResponse response = new WorkflowResponse();
            response.setTaskId(parentTaskId);
            response.setTaskType(TASK_TYPE_HIT_REPLICA);
            response.setStatus("done");
            response.setShots(shots);
            JSONObject respObj = JSONUtil.parseObj(JSONUtil.toJsonStr(response));
            respObj.set("styleAnalysis", JSONUtil.parseObj(JSONUtil.toJsonStr(styleAnalysis)));
            genTaskService.markSuccess(parentTaskId,
                    GenerateResult.builder().content(respObj.toString()).build());
            log.info("爆款图复刻完成, parentTaskId={}", parentTaskId);
        } catch (BusinessException e) {
            log.error("爆款图复刻业务异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
            throw e;
        } catch (Exception e) {
            log.error("爆款图复刻异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    private String buildReplicaLlmUserPrompt(HitReplicaRequest request) {
        StringBuilder sb = new StringBuilder();
        sb.append("爆款参考图: 已上传(base64)\n");
        sb.append("商品图: 已上传(base64)\n");
        if (request.getReplicaDimensions() != null && !request.getReplicaDimensions().isEmpty()) {
            sb.append("复刻维度: ").append(String.join(",", request.getReplicaDimensions())).append("\n");
        }
        sb.append("请分析参考图风格特征,并生成4张同风格复刻图的英文生图提示词。\n");
        return sb.toString();
    }

    // ============ 电商详情页 ============

    public Long submitDetailPage(Long userId, DetailPageRequest request) {
        validateDetailPageRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_DETAIL_PAGE, request.getLlmModelCode(),
                buildDetailPageSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeDetailPage(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeDetailPage(Long userId, Long parentTaskId, DetailPageRequest request) {
        String aspectRatio = (request.getAspectRatio() == null || request.getAspectRatio().isBlank())
                ? "3:4" : request.getAspectRatio();
        String referenceImage = pickFirstImage(request.getImages());
        String imageModelCode = request.getImageModelCode();
        List<String[]> styles = resolveDetailStyles(request);
        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行电商详情页生成, parentTaskId={}, 模块数={}, 风格数={}",
                    parentTaskId, request.getModules().size(), styles.size());

            // 1. LLM生成模块大纲(标题/文案/英文提示词),失败时使用默认提示词
            Map<String, JSONObject> outlineMap = buildDetailPageOutline(request);
            String extraPrompt = buildDetailExtraPrompt(request);

            // 2. 按 风格 x 模块 x 张数 循环生成
            for (String[] style : styles) {
                for (DetailPageModule module : request.getModules()) {
                    String[] def = DETAIL_PAGE_MODULES.get(module.getType());
                    if (def == null) {
                        continue;
                    }
                    int count = (module.getCount() == null || module.getCount() < 1) ? 1 : module.getCount();
                    JSONObject outline = outlineMap.get(module.getType());
                    String baseTitle = outline != null ? outline.getStr("title", def[0]) : def[0];
                    String content = outline != null ? outline.getStr("content", "") : "";
                    List<String> prompts = extractDetailPrompts(outline, def[1], count);

                    for (int i = 0; i < count; i++) {
                        String basePrompt = prompts.get(Math.min(i, prompts.size() - 1));
                        String prompt = basePrompt + ", " + style[2] + extraPrompt;
                        String title = baseTitle + (count > 1 ? " " + (i + 1) : "")
                                + (styles.size() > 1 ? " · " + style[1] : "");
                        String shotId = module.getType() + "_" + style[0] + "_" + (i + 1);

                        ShotResult shot = new ShotResult();
                        shot.setShotId(shotId);
                        shot.setType(module.getType());
                        shot.setTitle(title);
                        shot.setContent(content);
                        shot.setStatus("generating");
                        shots.add(shot);

                        JSONObject extra = new JSONObject();
                        extra.set("moduleType", module.getType());
                        extra.set("moduleName", def[0]);
                        extra.set("styleKey", style[0]);
                        extra.set("styleName", style[1]);
                        extra.set("sourceIndex", i);

                        String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage,
                                imageModelCode, shotId, extra);
                        Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_DETAIL_MODULE,
                                PLATFORM, parentTaskId, desc, null);
                        generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
                    }
                }
            }

            markWorkflowSuccess(parentTaskId, TASK_TYPE_DETAIL_PAGE, shots);
            log.info("电商详情页生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("电商详情页生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    private Map<String, JSONObject> buildDetailPageOutline(DetailPageRequest request) {
        Map<String, JSONObject> map = new LinkedHashMap<>();
        if (request.getLlmModelCode() == null || request.getLlmModelCode().isBlank()) {
            return map;
        }
        try {
            String userPrompt = buildDetailPageLlmUserPrompt(request);
            String raw = llmDispatchService.chat(request.getLlmModelCode(), DETAIL_PAGE_LLM_SYSTEM, userPrompt);
            String cleanJson = cleanJsonResponse(raw);
            if (cleanJson != null && cleanJson.startsWith("{")) {
                JSONObject obj = JSONUtil.parseObj(cleanJson);
                JSONArray arr = obj.getJSONArray("modules");
                if (arr != null) {
                    for (int i = 0; i < arr.size(); i++) {
                        JSONObject mod = arr.getJSONObject(i);
                        String type = mod.getStr("type");
                        if (type != null && DETAIL_PAGE_MODULES.containsKey(type)) {
                            map.put(type, mod);
                        }
                    }
                }
            } else {
                log.warn("详情页大纲LLM未返回有效JSON,使用默认提示词, raw={}", raw);
            }
        } catch (Exception e) {
            log.warn("详情页大纲LLM生成失败,使用默认提示词: {}", e.getMessage());
        }
        return map;
    }

    private List<String> extractDetailPrompts(JSONObject outline, String defaultPrompt, int count) {
        List<String> prompts = new ArrayList<>();
        if (outline != null) {
            prompts = toStringList(outline.getJSONArray("imagePrompts"));
        }
        if (prompts.isEmpty()) {
            prompts.add(defaultPrompt);
        }
        while (prompts.size() < count) {
            prompts.add(prompts.get(prompts.size() - 1));
        }
        return prompts;
    }

    private List<String[]> resolveDetailStyles(DetailPageRequest request) {
        List<String[]> styles = new ArrayList<>();
        if (request.getStyleCodes() != null) {
            for (String code : request.getStyleCodes()) {
                String[] style = DETAIL_PAGE_STYLES.get(code);
                if (style != null) {
                    styles.add(style);
                }
            }
        }
        if (request.getCustomStyles() != null) {
            int customIndex = 1;
            for (String custom : request.getCustomStyles()) {
                if (custom != null && !custom.isBlank()) {
                    styles.add(new String[]{"custom_" + customIndex, "自定义风格" + customIndex,
                            custom.trim()});
                    customIndex++;
                }
            }
        }
        if (styles.isEmpty()) {
            styles.add(DETAIL_PAGE_STYLES.get("minimal"));
        }
        if (styles.size() > DETAIL_PAGE_MAX_STYLES) {
            return new ArrayList<>(styles.subList(0, DETAIL_PAGE_MAX_STYLES));
        }
        return styles;
    }

    private String buildDetailPageLlmUserPrompt(DetailPageRequest request) {
        StringBuilder sb = new StringBuilder();
        sb.append("商品图片数量: ").append(request.getImages() == null ? 0 : request.getImages().size()).append("\n");
        String visualSummary = buildVisualSummary(request.getImages());
        sb.append("商品视觉摘要: ")
                .append(hasText(visualSummary) ? visualSummary : "未提供（不得编造商品外观、材质与参数）")
                .append("\n");
        if (hasText(request.getProductName())) {
            sb.append("商品名称: ").append(request.getProductName()).append("\n");
        }
        if (request.getBrandName() != null && !request.getBrandName().isBlank()) {
            sb.append("品牌名称: ").append(request.getBrandName()).append("\n");
        }
        sb.append("商品卖点与要求: ").append(request.getSellingPoints()).append("\n");
        if (request.getDesignNotes() != null && !request.getDesignNotes().isBlank()) {
            sb.append("设计额外要求: ").append(request.getDesignNotes()).append("\n");
        }
        if (request.getAvoidContent() != null && !request.getAvoidContent().isBlank()) {
            sb.append("规避内容: ").append(request.getAvoidContent()).append("\n");
        }
        sb.append("模块清单(类型:张数): ");
        for (DetailPageModule module : request.getModules()) {
            String[] def = DETAIL_PAGE_MODULES.get(module.getType());
            if (def == null) {
                continue;
            }
            int count = (module.getCount() == null || module.getCount() < 1) ? 1 : module.getCount();
            sb.append(module.getType()).append("(").append(def[0]).append("):").append(count).append("; ");
        }
        sb.append("\n整体风格: ");
        List<String[]> styles = resolveDetailStyles(request);
        for (int i = 0; i < styles.size(); i++) {
            if (i > 0) {
                sb.append(" / ");
            }
            sb.append(styles.get(i)[1]).append("(").append(styles.get(i)[2]).append(")");
        }
        sb.append("\n附加要求: ");
        if (Boolean.TRUE.equals(request.getNoText())) {
            sb.append("画面不出现文字; ");
        }
        if (Boolean.TRUE.equals(request.getNoPeople())) {
            sb.append("不出现人物; ");
        }
        if (Boolean.TRUE.equals(request.getNoEfficacy())) {
            sb.append("不夸大功效; ");
        }
        if (Boolean.TRUE.equals(request.getAudienceFit())) {
            sb.append("体现适用人群; ");
        }
        sb.append("\n请为每个模块生成标题、中文文案和对应张数的英文生图提示词。\n");
        return sb.toString();
    }

    private String buildDetailExtraPrompt(DetailPageRequest request) {
        StringBuilder sb = new StringBuilder();
        if (Boolean.TRUE.equals(request.getNoText())) {
            sb.append(", no text, no letters, no watermark");
        }
        if (Boolean.TRUE.equals(request.getNoPeople())) {
            sb.append(", no people, no human model");
        }
        if (Boolean.TRUE.equals(request.getNoEfficacy())) {
            sb.append(", avoid exaggerated efficacy claims");
        }
        if (Boolean.TRUE.equals(request.getAudienceFit())) {
            sb.append(", show target audience usage context");
        }
        if (request.getAvoidContent() != null && !request.getAvoidContent().isBlank()) {
            sb.append(", avoid: ").append(request.getAvoidContent().trim());
        }
        return sb.toString();
    }

    // ============ 商品换背景 ============

    public Long submitChangeBg(Long userId, ChangeBgRequest request) {
        validateChangeBgRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_CHANGE_BG, null, buildChangeBgSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeChangeBg(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeChangeBg(Long userId, Long parentTaskId, ChangeBgRequest request) {
        String aspectRatio = (request.getAspectRatio() == null || request.getAspectRatio().isBlank())
                ? "1:1" : request.getAspectRatio();
        String referenceImage = request.getImage();
        String imageModelCode = request.getImageModelCode();

        String baseScene;
        String sceneName;
        if (request.getCustomScene() != null && !request.getCustomScene().isBlank()) {
            baseScene = request.getCustomScene().trim();
            sceneName = "自定义场景";
        } else {
            String[] def = CHANGE_BG_SCENES.getOrDefault(request.getScene(), CHANGE_BG_SCENES.get("studio"));
            baseScene = def[1];
            sceneName = def[0];
        }

        String[] variations = {
                "front view, soft daylight, natural shadow",
                "slightly angled three-quarter view, warm lighting",
                "lifestyle close-up composition, shallow depth of field",
                "wide shot with negative space, balanced composition",
                "elevated top-down view, clean styling, crisp details",
                "side view with soft gradient backdrop, premium mood"
        };
        // 生成张数可配置(默认4张, 1-6张)
        int count = request.getCount() == null ? 4 : Math.max(1, Math.min(6, request.getCount()));
        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行商品换背景, parentTaskId={}, 场景={}, 张数={}", parentTaskId, sceneName, count);
            for (int i = 0; i < count; i++) {
                String title = "换背景图" + (i + 1) + " - " + sceneName;
                String prompt = "keep the product unchanged, replace background with " + baseScene
                        + ", " + variations[i % variations.length] + ", photorealistic, high detail";

                ShotResult shot = new ShotResult();
                shot.setShotId("change_bg_" + (i + 1));
                shot.setType("change_bg");
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                JSONObject extra = new JSONObject();
                extra.set("sceneName", sceneName);
                extra.set("sourceIndex", i);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage,
                        imageModelCode, "change_bg_" + (i + 1), extra);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_CHANGE_BG_IMAGE,
                        PLATFORM, parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
            }
            markWorkflowSuccess(parentTaskId, TASK_TYPE_CHANGE_BG, shots);
            log.info("商品换背景生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("商品换背景生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    // ============ 商品白底图 ============

    public Long submitWhiteBg(Long userId, WhiteBgRequest request) {
        validateWhiteBgRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_WHITE_BG, null, buildWhiteBgSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeWhiteBg(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeWhiteBg(Long userId, Long parentTaskId, WhiteBgRequest request) {
        String aspectRatio = "1:1";
        String imageModelCode = request.getImageModelCode();
        String prompt = "product on pure white background (#FFFFFF), centered composition, "
                + "soft natural shadow, even studio lighting, e-commerce standard, high detail";
        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行商品白底图, parentTaskId={}, 张数={}", parentTaskId, request.getImages().size());
            for (int i = 0; i < request.getImages().size(); i++) {
                String title = "白底图" + (i + 1);
                ShotResult shot = new ShotResult();
                shot.setShotId("white_bg_" + (i + 1));
                shot.setType("white_bg");
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                JSONObject extra = new JSONObject();
                extra.set("sourceIndex", i);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, request.getImages().get(i),
                        imageModelCode, "white_bg_" + (i + 1), extra);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_WHITE_BG_IMAGE,
                        PLATFORM, parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio,
                        request.getImages().get(i), shot);
            }
            markWorkflowSuccess(parentTaskId, TASK_TYPE_WHITE_BG, shots);
            log.info("商品白底图生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("商品白底图生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    // ============ 商品多视角图 ============

    public Long submitMultiView(Long userId, MultiViewRequest request) {
        validateMultiViewRequest(request);
        GenerateRequest taskReq = buildParentTaskRequest(TASK_TYPE_MULTI_VIEW, null, buildMultiViewSummary(request));
        Long parentTaskId = genTaskService.createTask(userId, taskReq);
        taskExecutor.execute(() -> executeMultiView(userId, parentTaskId, request));
        return parentTaskId;
    }

    private void executeMultiView(Long userId, Long parentTaskId, MultiViewRequest request) {
        String aspectRatio = (request.getAspectRatio() == null || request.getAspectRatio().isBlank())
                ? "1:1" : request.getAspectRatio();
        String referenceImage = request.getImage();
        String imageModelCode = request.getImageModelCode();
        List<ShotResult> shots = new ArrayList<>();
        try {
            log.info("开始执行商品多视角图, parentTaskId={}, 视角={}", parentTaskId, request.getViews());
            int index = 0;
            for (String view : request.getViews()) {
                String[] def = MULTI_VIEW_ANGLES.get(view);
                if (def == null) {
                    continue;
                }
                String title = def[0] + "视角图";
                String prompt = def[1] + ", keep the same product appearance, consistent color and details, clean background";

                ShotResult shot = new ShotResult();
                shot.setShotId("multi_view_" + view);
                shot.setType(view);
                shot.setTitle(title);
                shot.setStatus("generating");
                shots.add(shot);

                JSONObject extra = new JSONObject();
                extra.set("viewKey", view);
                extra.set("viewName", def[0]);
                extra.set("sourceIndex", index++);

                String desc = buildSubTaskMetaJson(title, prompt, aspectRatio, referenceImage,
                        imageModelCode, "multi_view_" + view, extra);
                Long subTaskId = genTaskService.createSubTask(userId, MODULE, SUB_TYPE_MULTI_VIEW_IMAGE,
                        PLATFORM, parentTaskId, desc, null);
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
            }
            markWorkflowSuccess(parentTaskId, TASK_TYPE_MULTI_VIEW, shots);
            log.info("商品多视角图生成完成, parentTaskId={}", parentTaskId);
        } catch (Exception e) {
            log.error("商品多视角图生成异常, parentTaskId={}", parentTaskId, e);
            genTaskService.markFailed(parentTaskId, e.getMessage());
        }
    }

    // ============ AI帮写卖点 ============

    public String aiWriteSellingPoints(Long userId, AiWriteSellingPointsRequest request) {
        if (request.getLlmModelCode() == null || request.getLlmModelCode().isBlank()) {
            throw new BusinessException(400, "LLM模型编码不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }

        String visualSummary = buildVisualSummary(request.getImages());
        StringBuilder userPrompt = new StringBuilder();
        userPrompt.append("商品图片: 已上传 ").append(request.getImages().size()).append(" 张\n");
        userPrompt.append("商品视觉摘要: ")
                .append(hasText(visualSummary) ? visualSummary : "未提供（不得编造商品外观、材质与参数）")
                .append("\n");
        if (request.getProductName() != null && !request.getProductName().isBlank()) {
            userPrompt.append("商品名称: ").append(request.getProductName()).append("\n");
        }
        if (request.getTargetPlatform() != null && !request.getTargetPlatform().isBlank()) {
            userPrompt.append("目标平台: ").append(request.getTargetPlatform()).append("\n");
        }
        userPrompt.append("请根据上述信息生成3-5条商品卖点文案。\n");

        try {
            String raw = llmDispatchService.chat(request.getLlmModelCode(), AI_WRITE_SELLING_POINTS_SYSTEM,
                    userPrompt.toString());
            if (raw == null || raw.isBlank()) {
                throw new BusinessException(500, "LLM未返回有效内容");
            }
            return raw.trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("AI帮写卖点失败", e);
            throw new BusinessException(500, "AI帮写卖点失败: " + e.getMessage());
        }
    }

    // ============ 重试子任务 ============

    public Long retrySubTask(Long userId, Long subTaskId) {
        TaskVO subTask = genTaskService.getTaskDetail(subTaskId);
        if (subTask == null) {
            throw new BusinessException(404, "子任务不存在");
        }
        if (!MODULE.equals(subTask.getModule())) {
            throw new BusinessException(400, "非电商任务,不支持重试");
        }
        // 校验子任务归属：通过父任务校验当前用户是否有权操作
        Long parentTaskId = subTask.getParentTaskId();
        if (parentTaskId == null) {
            throw new BusinessException(400, "子任务缺少父任务,不支持重试");
        }
        genTaskService.getUserTask(userId, parentTaskId);
        String desc = subTask.getUserPrompt();
        if (desc == null || desc.isBlank() || !desc.startsWith("{")) {
            throw new BusinessException(400, "子任务元数据缺失,无法重试");
        }
        JSONObject meta;
        try {
            meta = JSONUtil.parseObj(desc);
        } catch (Exception e) {
            throw new BusinessException(400, "子任务元数据解析失败");
        }
        String title = meta.getStr("title", "重试任务");
        String prompt = meta.getStr("prompt");
        String aspectRatio = meta.getStr("aspectRatio", "1:1");
        String referenceImage = meta.getStr("referenceImage");
        String imageModelCode = meta.getStr("imageModelCode");
        String shotId = meta.getStr("type", "retry");

        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "重试提示词缺失");
        }
        if (imageModelCode == null || imageModelCode.isBlank()) {
            throw new BusinessException(400, "图片模型编码缺失");
        }

        // 异步执行重试
        final String finalTitle = title;
        final String finalShotId = shotId;
        taskExecutor.execute(() -> {
            ShotResult shot = new ShotResult();
            shot.setShotId(finalShotId);
            shot.setType(finalShotId);
            shot.setTitle(finalTitle);
            shot.setStatus("generating");
            try {
                generateImageForSubTask(subTaskId, imageModelCode, prompt, aspectRatio, referenceImage, shot);
                log.info("子任务重试完成, subTaskId={}, status={}", subTaskId, shot.getStatus());
            } catch (Exception e) {
                log.error("子任务重试异常, subTaskId={}", subTaskId, e);
            }
        });
        return subTaskId;
    }

    // ============ 通用辅助方法 ============

    private void generateImageForSubTask(Long subTaskId, String imageModelCode, String prompt,
                                          String aspectRatio, String referenceImage, ShotResult shot) {
        try {
            String resp = imageDispatchService.generateImage(imageModelCode, prompt, aspectRatio, referenceImage);
            List<String> urls = XiaohongshuImageFlow.extractImageUrls(resp);
            if (urls == null || urls.isEmpty()) {
                String snippet = resp == null ? "null" : (resp.length() > 300 ? resp.substring(0, 300) : resp);
                shot.setStatus("failed");
                shot.setErrorMsg("图像生成失败: 未返回图片数据, 响应: " + snippet);
                genTaskService.markFailed(subTaskId, "图像生成失败: 未返回图片数据, 响应: " + snippet);
                return;
            }
            String imageUrl = urls.get(0);
            shot.setImageUrl(imageUrl);
            shot.setStatus("done");
            GenerateResult result = GenerateResult.builder()
                    .imageUrls(Collections.singletonList(imageUrl))
                    // 有模块文案时写入结果内容，保证A+/详情页等子任务可展示并复制文案
                    .content(shot.getContent() != null && !shot.getContent().isBlank()
                            ? shot.getContent() : shot.getTitle())
                    .build();
            genTaskService.markSuccess(subTaskId, result);
        } catch (Exception e) {
            log.warn("子任务图像生成异常, subTaskId={}, error={}", subTaskId, e.getMessage());
            shot.setStatus("failed");
            shot.setErrorMsg(e.getMessage());
            genTaskService.markFailed(subTaskId, e.getMessage());
        }
    }

    private void markWorkflowSuccess(Long parentTaskId, String taskType, List<ShotResult> shots) {
        WorkflowResponse response = new WorkflowResponse();
        response.setTaskId(parentTaskId);
        response.setTaskType(taskType);
        response.setStatus("done");
        response.setShots(shots);
        genTaskService.markSuccess(parentTaskId,
                GenerateResult.builder().content(JSONUtil.toJsonStr(response)).build());
    }

    private GenerateRequest buildParentTaskRequest(String taskType, String llmModelCode, String userPrompt) {
        GenerateRequest req = new GenerateRequest();
        req.setModule(MODULE);
        req.setTaskType(taskType);
        req.setPlatform(PLATFORM);
        req.setBrand("电商");
        req.setLlmModel(llmModelCode);
        req.setUserPrompt(userPrompt);
        return req;
    }

    // 父任务 userPrompt 只保留短摘要,避免把整段请求JSON写入历史回填

    private String buildProductSetSummary(ProductSetRequest request) {
        int imageCount = request.getImages() == null ? 0 : request.getImages().size();
        return "商品套图 · " + imageCount + " 张参考图";
    }

    private String buildAplusSummary(AplusDetailRequest request) {
        int moduleCount = request.getModules() == null ? 0 : request.getModules().size();
        return "A+详情 · " + moduleCount + " 个模块";
    }

    private String buildWearingSummary(WearingRequest request) {
        int imageCount = request.getImages() == null ? 0 : request.getImages().size();
        return "服饰穿搭 · " + imageCount + " 张参考图";
    }

    private String buildHitReplicaSummary(HitReplicaRequest request) {
        // 爆款参考图 + 商品图
        return "爆款复刻 · 2 张参考图";
    }

    private String buildDetailPageSummary(DetailPageRequest request) {
        int moduleCount = request.getModules() == null ? 0 : request.getModules().size();
        return "电商详情页 · " + moduleCount + " 个模块";
    }

    private String buildChangeBgSummary(ChangeBgRequest request) {
        int count = request.getCount() == null ? 4 : request.getCount();
        return "商品换背景 · " + count + " 张";
    }

    private String buildWhiteBgSummary(WhiteBgRequest request) {
        int imageCount = request.getImages() == null ? 0 : request.getImages().size();
        return "商品白底图 · " + imageCount + " 张";
    }

    private String buildMultiViewSummary(MultiViewRequest request) {
        int viewCount = request.getViews() == null ? 0 : request.getViews().size();
        return "商品多视角图 · " + viewCount + " 个视角";
    }

    private String buildSubTaskMetaJson(String title, String prompt, String aspectRatio,
                                         String referenceImage, String imageModelCode, String type) {
        JSONObject meta = new JSONObject();
        meta.set("title", title);
        meta.set("prompt", prompt);
        meta.set("aspectRatio", aspectRatio);
        meta.set("referenceImage", referenceImage);
        meta.set("imageModelCode", imageModelCode);
        meta.set("type", type);
        return meta.toString();
    }

    private String buildSubTaskMetaJson(String title, String prompt, String aspectRatio,
                                         String referenceImage, String imageModelCode, String type,
                                         JSONObject extra) {
        JSONObject meta = new JSONObject();
        meta.set("title", title);
        meta.set("prompt", prompt);
        meta.set("aspectRatio", aspectRatio);
        meta.set("referenceImage", referenceImage);
        meta.set("imageModelCode", imageModelCode);
        meta.set("type", type);
        if (extra != null) {
            meta.putAll(extra);
        }
        return meta.toString();
    }

    /**
     * 商品视觉摘要：配置视觉模型后，先从商品图提取类型/颜色/材质/结构/包装文字，
     * 再注入卖点与生图提示词；未配置或失败时返回空串，由提示词明确“不得编造”。
     */
    private String buildVisualSummary(List<String> images) {
        if (visionModel == null || visionModel.isBlank() || images == null || images.isEmpty()) {
            return "";
        }
        String image = images.get(0);
        if (image == null || image.isBlank() || image.length() > 6_000_000) {
            return "";
        }
        String system = "你是商品视觉分析助手。只输出一个 JSON 对象，不要代码块或解释。\n"
                + "字段：productType、colors、material、structure、packagingText、confidence。\n"
                + "只描述画面中可见的信息，无法确认的字段用空字符串，禁止猜测品牌或参数。\n"
                + PromptPolicy.JSON_ONLY;
        try {
            String raw = deepSeekClient.chatVision(visionModel, system,
                    "请分析这张商品图，输出商品视觉摘要 JSON。", image);
            String cleaned = cleanJsonResponse(raw);
            return PromptPolicy.limit(cleaned, 600);
        } catch (Exception e) {
            log.warn("商品视觉摘要生成失败，将使用显式缺失提示: {}", e.getMessage());
            return "";
        }
    }

    private boolean hasText(String text) {
        return text != null && !text.isBlank();
    }

    private String cleanJsonResponse(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim();
        if (cleaned.startsWith("```json")) {
            cleaned = cleaned.substring(7);
        } else if (cleaned.startsWith("```")) {
            cleaned = cleaned.substring(3);
        }
        if (cleaned.endsWith("```")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        cleaned = cleaned.trim();
        int firstBrace = cleaned.indexOf('{');
        int lastBrace = cleaned.lastIndexOf('}');
        if (firstBrace < 0 || lastBrace < firstBrace) {
            return cleaned;
        }
        return cleaned.substring(firstBrace, lastBrace + 1).trim();
    }

    private List<String> toStringList(JSONArray arr) {
        List<String> list = new ArrayList<>();
        if (arr == null) {
            return list;
        }
        for (Object item : arr) {
            if (item != null) {
                list.add(Objects.toString(item, ""));
            }
        }
        return list;
    }

    private String pickFirstImage(List<String> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        return images.get(0);
    }

    // ============ 请求参数校验 ============

    private void validateProductSetRequest(ProductSetRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateAplusRequest(AplusDetailRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateWearingRequest(WearingRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateHitReplicaRequest(HitReplicaRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getReferenceImage() == null || request.getReferenceImage().isBlank()) {
            throw new BusinessException(400, "爆款参考图不能为空");
        }
        if (request.getProductImage() == null || request.getProductImage().isBlank()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateDetailPageRequest(DetailPageRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImages().size() > 10) {
            throw new BusinessException(400, "商品图最多上传10张");
        }
        if (request.getSellingPoints() == null || request.getSellingPoints().isBlank()) {
            throw new BusinessException(400, "商品卖点不能为空");
        }
        if (request.getModules() == null || request.getModules().isEmpty()) {
            throw new BusinessException(400, "请至少选择1个详情页模块");
        }
        int totalPerStyle = 0;
        for (DetailPageModule module : request.getModules()) {
            if (module == null || module.getType() == null || !DETAIL_PAGE_MODULES.containsKey(module.getType())) {
                throw new BusinessException(400, "存在未知的详情页模块");
            }
            int count = module.getCount() == null ? 1 : module.getCount();
            if (count < 1 || count > 8) {
                throw new BusinessException(400, "单个模块张数需在1-8之间");
            }
            totalPerStyle += count;
        }
        int styleCount = 0;
        if (request.getStyleCodes() != null) {
            for (String code : request.getStyleCodes()) {
                if (DETAIL_PAGE_STYLES.containsKey(code)) {
                    styleCount++;
                }
            }
        }
        if (request.getCustomStyles() != null) {
            for (String custom : request.getCustomStyles()) {
                if (custom != null && !custom.isBlank()) {
                    styleCount++;
                }
            }
        }
        if (styleCount == 0) {
            styleCount = 1;
        }
        if (styleCount > DETAIL_PAGE_MAX_STYLES) {
            throw new BusinessException(400, "最多选择3种风格");
        }
        if (totalPerStyle * styleCount > DETAIL_PAGE_MAX_IMAGES) {
            throw new BusinessException(400, "单次生成总张数不能超过" + DETAIL_PAGE_MAX_IMAGES + "张");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateChangeBgRequest(ChangeBgRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImage() == null || request.getImage().isBlank()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateWhiteBgRequest(WhiteBgRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImages() == null || request.getImages().isEmpty()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getImages().size() > 10) {
            throw new BusinessException(400, "商品图最多上传10张");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }

    private void validateMultiViewRequest(MultiViewRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        if (request.getImage() == null || request.getImage().isBlank()) {
            throw new BusinessException(400, "商品图不能为空");
        }
        if (request.getViews() == null || request.getViews().isEmpty()) {
            throw new BusinessException(400, "请至少选择1个视角");
        }
        for (String view : request.getViews()) {
            if (view == null || !MULTI_VIEW_ANGLES.containsKey(view)) {
                throw new BusinessException(400, "存在未知的视角类型");
            }
        }
        if (request.getViews().size() > 8) {
            throw new BusinessException(400, "视角最多选择8个");
        }
        if (request.getImageModelCode() == null || request.getImageModelCode().isBlank()) {
            throw new BusinessException(400, "图片生成模型编码不能为空");
        }
    }
}
