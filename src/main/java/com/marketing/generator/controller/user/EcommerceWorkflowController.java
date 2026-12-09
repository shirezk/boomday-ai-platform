package com.marketing.generator.controller.user;

import cn.hutool.json.JSONUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.EcommerceWorkflowDTO.AplusDetailRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.AiWriteSellingPointsRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ChangeBgRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageModule;
import com.marketing.generator.dto.EcommerceWorkflowDTO.DetailPageRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.HitReplicaRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.MultiViewRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.ProductSetRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WearingRequest;
import com.marketing.generator.dto.EcommerceWorkflowDTO.WhiteBgRequest;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.EcommerceWorkflowService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

@Tag(name = "电商详情页工作流")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/ecommerce")
public class EcommerceWorkflowController {

    private static final String MODULE_ECOMMERCE = "ecommerce";

    private final EcommerceWorkflowService ecommerceWorkflowService;
    private final PointsService pointsService;
    private final FeaturePointsService featurePointsService;
    private final MembershipBenefitService membershipBenefitService;
    private final GenTaskService genTaskService;

    public EcommerceWorkflowController(EcommerceWorkflowService ecommerceWorkflowService,
                                         PointsService pointsService,
                                         FeaturePointsService featurePointsService,
                                         MembershipBenefitService membershipBenefitService,
                                         GenTaskService genTaskService) {
        this.ecommerceWorkflowService = ecommerceWorkflowService;
        this.pointsService = pointsService;
        this.featurePointsService = featurePointsService;
        this.membershipBenefitService = membershipBenefitService;
        this.genTaskService = genTaskService;
    }

    // ============ 商品套图 ============

    @Operation(summary = "提交商品套图生成", description = "上传商品图,异步生成7张标准套图(主图+白底+场景×2+细节×2+卖点)")
    @PostMapping("/product-set/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitProductSet(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        ProductSetRequest request = parseProductSetRequest(body);
        String featureCode = "ecommerce:product_set";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        Long taskId = ecommerceWorkflowService.submitProductSet(userId, request);
        if (cost > 0) {
            pointsService.deduct(userId, cost, taskId, featureCode, "商品套图生成", MODULE_ECOMMERCE);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return Result.success(result);
    }

    @Operation(summary = "查询商品套图任务详情", description = "查询商品套图任务及其子任务")
    @GetMapping("/product-set/{taskId}")
    public Result<TaskVO> getProductSet(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ A+详情 ============

    @Operation(summary = "提交A+详情生成", description = "上传商品图,异步生成亚马逊A+详情页图文模块")
    @PostMapping("/aplus/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitAplusDetail(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        AplusDetailRequest request = parseAplusRequest(body);
        String featureCode = "ecommerce:aplus";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        Long taskId = ecommerceWorkflowService.submitAplusDetail(userId, request);
        if (cost > 0) {
            pointsService.deduct(userId, cost, taskId, featureCode, "A+详情生成", MODULE_ECOMMERCE);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return Result.success(result);
    }

    @Operation(summary = "查询A+详情任务详情", description = "查询A+详情任务及其子任务")
    @GetMapping("/aplus/{taskId}")
    public Result<TaskVO> getAplusDetail(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 服饰穿搭 ============

    @Operation(summary = "提交服饰穿搭生成", description = "上传商品图,异步生成4张模特穿戴图")
    @PostMapping("/wearing/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitWearing(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        WearingRequest request = parseWearingRequest(body);
        String featureCode = "ecommerce:wearing";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        Long taskId = ecommerceWorkflowService.submitWearing(userId, request);
        if (cost > 0) {
            pointsService.deduct(userId, cost, taskId, featureCode, "服饰穿搭生成", MODULE_ECOMMERCE);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return Result.success(result);
    }

    @Operation(summary = "查询服饰穿搭任务详情", description = "查询服饰穿搭任务及其子任务")
    @GetMapping("/wearing/{taskId}")
    public Result<TaskVO> getWearing(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 爆款图复刻 ============

    @Operation(summary = "提交爆款图复刻生成", description = "上传爆款参考图+商品图,LLM提取风格特征后异步生成4张复刻图")
    @PostMapping("/replica/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitHitReplica(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        HitReplicaRequest request = parseHitReplicaRequest(body);
        String featureCode = "ecommerce:replica";
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        Long taskId = ecommerceWorkflowService.submitHitReplica(userId, request);
        if (cost > 0) {
            pointsService.deduct(userId, cost, taskId, featureCode, "爆款图复刻生成", MODULE_ECOMMERCE);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return Result.success(result);
    }

    @Operation(summary = "查询爆款图复刻任务详情", description = "查询爆款图复刻任务及其子任务")
    @GetMapping("/replica/{taskId}")
    public Result<TaskVO> getHitReplica(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 电商详情页 ============

    @Operation(summary = "提交电商详情页生成", description = "多模块自由组合,异步生成整套电商图文详情页")
    @PostMapping("/detail-page/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitDetailPage(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        DetailPageRequest request = parseDetailPageRequest(body);
        return submitWorkflow(userId, "ecommerce:detail_page", "详情页生成",
                () -> ecommerceWorkflowService.submitDetailPage(userId, request));
    }

    @Operation(summary = "查询电商详情页任务详情", description = "查询详情页任务及其模块子任务")
    @GetMapping("/detail-page/{taskId}")
    public Result<TaskVO> getDetailPage(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 商品换背景 ============

    @Operation(summary = "提交商品换背景生成", description = "商品主体不变,异步生成4张不同背景的商拍图")
    @PostMapping("/change-bg/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitChangeBg(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        ChangeBgRequest request = parseChangeBgRequest(body);
        return submitWorkflow(userId, "ecommerce:change_bg", "商品换背景生成",
                () -> ecommerceWorkflowService.submitChangeBg(userId, request));
    }

    @Operation(summary = "查询商品换背景任务详情", description = "查询换背景任务及其子任务")
    @GetMapping("/change-bg/{taskId}")
    public Result<TaskVO> getChangeBg(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 商品白底图 ============

    @Operation(summary = "提交商品白底图生成", description = "批量生成纯白底商品图,最多10张")
    @PostMapping("/white-bg/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitWhiteBg(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        WhiteBgRequest request = parseWhiteBgRequest(body);
        return submitWorkflow(userId, "ecommerce:white_bg", "商品白底图生成",
                () -> ecommerceWorkflowService.submitWhiteBg(userId, request));
    }

    @Operation(summary = "查询商品白底图任务详情", description = "查询白底图任务及其子任务")
    @GetMapping("/white-bg/{taskId}")
    public Result<TaskVO> getWhiteBg(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ 商品多视角图 ============

    @Operation(summary = "提交商品多视角图生成", description = "按固定机位生成商品多视角图,最多8个视角")
    @PostMapping("/multi-view/submit")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> submitMultiView(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        MultiViewRequest request = parseMultiViewRequest(body);
        return submitWorkflow(userId, "ecommerce:multi_view", "商品多视角图生成",
                () -> ecommerceWorkflowService.submitMultiView(userId, request));
    }

    @Operation(summary = "查询商品多视角图任务详情", description = "查询多视角任务及其子任务")
    @GetMapping("/multi-view/{taskId}")
    public Result<TaskVO> getMultiView(@PathVariable Long taskId) {
        Long userId = requireLogin();
        return Result.success(getOwnedTaskDetail(userId, taskId));
    }

    // ============ AI帮写卖点 ============

    @Operation(summary = "AI帮写卖点", description = "根据商品图和基本信息,同步生成卖点文案")
    @PostMapping("/ai-write/selling-points")
    @ExperienceQuota("text")
    public Result<String> aiWriteSellingPoints(@RequestBody Map<String, Object> body) {
        Long userId = requireLogin();
        AiWriteSellingPointsRequest request = parseAiWriteRequest(body);
        String featureCode = request.getFeatureCode();
        if (featureCode == null || featureCode.isBlank()) {
            featureCode = "ecommerce:product_set";
        }
        if (!"ecommerce:product_set".equals(featureCode) && !"ecommerce:detail_page".equals(featureCode)) {
            throw new BusinessException(400, "不支持的AI帮写功能码");
        }
        membershipBenefitService.requireFeature(userId, featureCode);
        // AI帮写为轻量文本生成,独立低价计费,避免按整套生成价格扣费
        String costCode = "ecommerce:ai_write";
        if (!featurePointsService.isFeatureEnabled(costCode)) {
            throw new BusinessException(403, "AI帮写功能暂未开放");
        }
        int cost = featurePointsService.getCost(costCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        String content = ecommerceWorkflowService.aiWriteSellingPoints(userId, request);
        if (cost > 0) {
            pointsService.deduct(userId, cost, null, costCode, "AI帮写卖点", MODULE_ECOMMERCE);
        }
        return Result.success(content);
    }

    // ============ 重试子任务 ============

    @Operation(summary = "重试子任务", description = "重试单个子任务,重新生成图片")
    @PostMapping("/retry/{subTaskId}")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> retrySubTask(@PathVariable Long subTaskId) {
        Long userId = requireLogin();
        Long taskId = ecommerceWorkflowService.retrySubTask(userId, subTaskId);
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        result.put("message", "重试任务已提交");
        return Result.success(result);
    }

    // ============ 私有辅助方法 ============

    private Long requireLogin() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    // 查询任务详情前先校验归属，非当前用户任务直接抛出403
    private TaskVO getOwnedTaskDetail(Long userId, Long taskId) {
        genTaskService.getUserTask(userId, taskId);
        return genTaskService.getTaskDetail(taskId);
    }

    @SuppressWarnings("unchecked")
    private ProductSetRequest parseProductSetRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        ProductSetRequest request = new ProductSetRequest();
        Object imagesObj = body.get("images");
        if (imagesObj instanceof java.util.List<?> list) {
            request.setImages(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setTargetPlatform(Objects.toString(body.get("targetPlatform"), null));
        request.setTargetMarket(Objects.toString(body.get("targetMarket"), null));
        request.setLanguage(Objects.toString(body.get("language"), null));
        request.setAspectRatio(Objects.toString(body.get("aspectRatio"), null));
        request.setSellingPoints(Objects.toString(body.get("sellingPoints"), null));
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    @SuppressWarnings("unchecked")
    private AplusDetailRequest parseAplusRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        AplusDetailRequest request = new AplusDetailRequest();
        Object imagesObj = body.get("images");
        if (imagesObj instanceof java.util.List<?> list) {
            request.setImages(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setTitle(Objects.toString(body.get("title"), null));
        request.setSellingPoints(Objects.toString(body.get("sellingPoints"), null));
        request.setBrand(Objects.toString(body.get("brand"), null));
        Object modulesObj = body.get("modules");
        if (modulesObj instanceof java.util.List<?> list) {
            request.setModules(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    @SuppressWarnings("unchecked")
    private WearingRequest parseWearingRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        WearingRequest request = new WearingRequest();
        Object imagesObj = body.get("images");
        if (imagesObj instanceof java.util.List<?> list) {
            request.setImages(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setProductType(Objects.toString(body.get("productType"), null));
        request.setModelGender(Objects.toString(body.get("modelGender"), null));
        request.setModelAge(Objects.toString(body.get("modelAge"), null));
        request.setModelHair(Objects.toString(body.get("modelHair"), null));
        request.setModelSkin(Objects.toString(body.get("modelSkin"), null));
        request.setScene(Objects.toString(body.get("scene"), null));
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    private HitReplicaRequest parseHitReplicaRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        HitReplicaRequest request = new HitReplicaRequest();
        request.setReferenceImage(Objects.toString(body.get("referenceImage"), null));
        request.setProductImage(Objects.toString(body.get("productImage"), null));
        Object dimensionsObj = body.get("replicaDimensions");
        if (dimensionsObj instanceof java.util.List<?> list) {
            request.setReplicaDimensions(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    @SuppressWarnings("unchecked")
    private AiWriteSellingPointsRequest parseAiWriteRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        AiWriteSellingPointsRequest request = new AiWriteSellingPointsRequest();
        Object imagesObj = body.get("images");
        if (imagesObj instanceof java.util.List<?> list) {
            request.setImages(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setProductName(Objects.toString(body.get("productName"), null));
        request.setTargetPlatform(Objects.toString(body.get("targetPlatform"), null));
        request.setFeatureCode(Objects.toString(body.get("featureCode"), null));
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        return request;
    }

    @SuppressWarnings("unchecked")
    private DetailPageRequest parseDetailPageRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        DetailPageRequest request = new DetailPageRequest();
        Object imagesObj = body.get("images");
        if (imagesObj instanceof java.util.List<?> list) {
            request.setImages(list.stream()
                    .filter(Objects::nonNull)
                    .map(Object::toString)
                    .toList());
        }
        request.setBrandName(Objects.toString(body.get("brandName"), null));
        request.setSellingPoints(Objects.toString(body.get("sellingPoints"), null));
        request.setDesignNotes(Objects.toString(body.get("designNotes"), null));
        request.setAvoidContent(Objects.toString(body.get("avoidContent"), null));
        Object modulesObj = body.get("modules");
        if (modulesObj instanceof java.util.List<?> list) {
            java.util.List<DetailPageModule> modules = new java.util.ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    DetailPageModule module = new DetailPageModule();
                    module.setType(Objects.toString(map.get("type"), null));
                    Object count = map.get("count");
                    if (count instanceof Number number) {
                        module.setCount(number.intValue());
                    } else if (count != null) {
                        try {
                            module.setCount(Integer.parseInt(count.toString()));
                        } catch (NumberFormatException ignored) {
                            module.setCount(1);
                        }
                    }
                    modules.add(module);
                }
            }
            request.setModules(modules);
        }
        request.setStyleCodes(toStringList(body.get("styleCodes")));
        request.setCustomStyles(toStringList(body.get("customStyles")));
        request.setAspectRatio(Objects.toString(body.get("aspectRatio"), null));
        request.setResolution(Objects.toString(body.get("resolution"), null));
        request.setAudienceFit(asBoolean(body.get("audienceFit")));
        request.setNoText(asBoolean(body.get("noText")));
        request.setNoPeople(asBoolean(body.get("noPeople")));
        request.setNoEfficacy(asBoolean(body.get("noEfficacy")));
        request.setLlmModelCode(Objects.toString(body.get("llmModelCode"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    private ChangeBgRequest parseChangeBgRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        ChangeBgRequest request = new ChangeBgRequest();
        request.setImage(Objects.toString(body.get("image"), null));
        request.setScene(Objects.toString(body.get("scene"), null));
        request.setCustomScene(Objects.toString(body.get("customScene"), null));
        request.setAspectRatio(Objects.toString(body.get("aspectRatio"), null));
        // 生成张数可选，未传时由 service 默认4张，显式传入时校验1-6
        Object countObj = body.get("count");
        if (countObj != null) {
            int count;
            try {
                count = Integer.parseInt(countObj.toString());
            } catch (NumberFormatException e) {
                throw new BusinessException(400, "生成张数必须为1-6之间的整数");
            }
            if (count < 1 || count > 6) {
                throw new BusinessException(400, "生成张数需在1-6之间");
            }
            request.setCount(count);
        }
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    private WhiteBgRequest parseWhiteBgRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        WhiteBgRequest request = new WhiteBgRequest();
        request.setImages(toStringList(body.get("images")));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    private MultiViewRequest parseMultiViewRequest(Map<String, Object> body) {
        if (body == null || body.isEmpty()) {
            throw new BusinessException(400, "请求参数不能为空");
        }
        MultiViewRequest request = new MultiViewRequest();
        request.setImage(Objects.toString(body.get("image"), null));
        request.setViews(toStringList(body.get("views")));
        request.setAspectRatio(Objects.toString(body.get("aspectRatio"), null));
        request.setImageModelCode(Objects.toString(body.get("imageModelCode"), null));
        return request;
    }

    private java.util.List<String> toStringList(Object value) {
        if (!(value instanceof java.util.List<?> list)) {
            return null;
        }
        return list.stream()
                .filter(Objects::nonNull)
                .map(Object::toString)
                .toList();
    }

    private Boolean asBoolean(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value == null) {
            return Boolean.FALSE;
        }
        return Boolean.parseBoolean(value.toString());
    }

    private Result<Map<String, Object>> submitWorkflow(Long userId, String featureCode, String actionName,
                                                        Supplier<Long> submitter) {
        membershipBenefitService.requireFeature(userId, featureCode);
        int cost = featurePointsService.getCost(featureCode);
        Integer balance = pointsService.getBalance(userId);
        if (balance < cost) {
            throw new BusinessException(400, "积分不足,需要" + cost + "积分");
        }
        Long taskId = submitter.get();
        if (cost > 0) {
            pointsService.deduct(userId, cost, taskId, featureCode, actionName, MODULE_ECOMMERCE);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        return Result.success(result);
    }
}
