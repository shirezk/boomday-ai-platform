package com.marketing.generator.controller.admin;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.ImageDispatchService;
import com.marketing.generator.service.LlmModelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "LLM模型健康检查")
@RestController
@RequestMapping("/api/admin/llm-models/{id}/health")
@SecurityRequirement(name = "Bearer JWT")
public class AdminModelHealthController {

    private final SysLlmModelMapper sysLlmModelMapper;
    private final LlmModelService llmModelService;
    private final ImageDispatchService imageDispatchService;

    public AdminModelHealthController(SysLlmModelMapper sysLlmModelMapper, LlmModelService llmModelService,
                                      ImageDispatchService imageDispatchService) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.llmModelService = llmModelService;
        this.imageDispatchService = imageDispatchService;
    }

    @Operation(summary = "测试模型连通性",
            description = "文本模型发送轻量对话请求；图片模型发起一次真实生图（会消耗第三方少量额度）；视频模型请通过工作室试拍验证")
    @PostMapping("/test")
    public Result<Map<String, Object>> testConnectivity(@PathVariable Long id) {
        SysLlmModel model = sysLlmModelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(404, "模型不存在");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        long start = System.currentTimeMillis();
        boolean healthy = true;
        boolean probeSupported = true;
        String errorMsg = null;
        try {
            if ("text".equals(model.getModelType())) {
                llmModelService.testModelConnectivity(model.getCode());
            } else if ("image".equals(model.getModelType())) {
                // 图片模型走一次真实生图，直接暴露 Key/额度/模型名配置问题
                imageDispatchService.generateImage(model.getCode(),
                        "a simple red apple on a clean white background, product photo", "1:1");
            } else {
                probeSupported = false;
                errorMsg = "视频模型暂不支持一键探活，请在 AI短视频工作室试拍第 1 镜验证";
            }
        } catch (Exception e) {
            healthy = false;
            errorMsg = e.getMessage();
        }
        long elapsed = System.currentTimeMillis() - start;

        SysLlmModel update = new SysLlmModel();
        update.setId(id);
        update.setLastHealthStatus(healthy ? "healthy" : "unhealthy");
        update.setLastHealthTime(LocalDateTime.now());
        sysLlmModelMapper.updateById(update);

        result.put("healthy", healthy);
        result.put("probeSupported", probeSupported);
        result.put("responseMs", elapsed);
        result.put("errorMsg", errorMsg);
        result.put("lastHealthTime", update.getLastHealthTime());
        return Result.success(result);
    }

    @Operation(summary = "更新自动降级配置")
    @PutMapping("/auto-fallback")
    public Result<Void> updateAutoFallback(@PathVariable Long id, @RequestParam Integer enabled) {
        SysLlmModel update = new SysLlmModel();
        update.setId(id);
        update.setAutoFallback(enabled);
        sysLlmModelMapper.updateById(update);
        return Result.success();
    }
}
