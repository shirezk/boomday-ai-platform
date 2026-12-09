package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.PaymentConfig;
import com.marketing.generator.mapper.PaymentConfigMapper;
import com.marketing.generator.service.PaymentConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "支付配置管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/payment-config")
public class AdminPaymentConfigController {

    private final PaymentConfigMapper paymentConfigMapper;
    private final PaymentConfigService paymentConfigService;

    public AdminPaymentConfigController(PaymentConfigMapper paymentConfigMapper,
                                        PaymentConfigService paymentConfigService) {
        this.paymentConfigMapper = paymentConfigMapper;
        this.paymentConfigService = paymentConfigService;
    }

    @Operation(summary = "查询全部支付配置", description = "返回全部支付宝配置项（含敏感字段标记，敏感值不在列表返回）")
    @GetMapping("/list")
    public Result<List<PaymentConfig>> list() {
        List<PaymentConfig> list = paymentConfigMapper.selectList(
                new LambdaQueryWrapper<PaymentConfig>()
                        .orderByAsc(PaymentConfig::getId));
        list.forEach(c -> {
            if (c.getIsSecret() != null && c.getIsSecret() == 1) {
                c.setConfigValue("");
            }
        });
        return Result.success(list);
    }

    @Operation(summary = "保存支付配置", description = "更新某个配置项的值，body: {configKey, configValue}")
    @PostMapping("/save")
    public Result<Void> save(@RequestBody SaveDTO dto) {
        if (dto.getConfigKey() == null || dto.getConfigKey().isBlank()) {
            throw new BusinessException(400, "配置键不能为空");
        }
        paymentConfigService.saveOrUpdate(dto.getConfigKey(), dto.getConfigValue());
        return Result.success(null);
    }

    @Operation(summary = "切换配置启用状态")
    @PostMapping("/{id}/toggle")
    public Result<Void> toggle(@PathVariable Long id) {
        PaymentConfig config = paymentConfigMapper.selectById(id);
        if (config == null) {
            throw new BusinessException(404, "配置项不存在");
        }
        int newEnabled = (config.getEnabled() == null || config.getEnabled() == 0) ? 1 : 0;
        config.setEnabled(newEnabled);
        paymentConfigMapper.updateById(config);
        return Result.success(null);
    }

    @lombok.Data
    public static class SaveDTO {
        private String configKey;
        private String configValue;
    }
}
