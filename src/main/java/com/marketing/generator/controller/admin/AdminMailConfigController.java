package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.MailConfigCreateDTO;
import com.marketing.generator.dto.MailConfigPageQuery;
import com.marketing.generator.dto.MailConfigUpdateDTO;
import com.marketing.generator.dto.MailConfigVO;
import com.marketing.generator.dto.MailTestDTO;
import com.marketing.generator.service.MailConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "邮件配置管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/mail-configs")
public class AdminMailConfigController {

    private final MailConfigService mailConfigService;

    public AdminMailConfigController(MailConfigService mailConfigService) {
        this.mailConfigService = mailConfigService;
    }

    @Operation(summary = "创建邮件配置", description = "创建邮件发送配置，SMTP授权码经AES加密后入库")
    @PostMapping
    public Result<Long> create(@RequestBody @Valid MailConfigCreateDTO dto) {
        return Result.success(mailConfigService.create(dto));
    }

    @Operation(summary = "更新邮件配置", description = "更新邮件配置信息，password为空则不修改，非空则重新加密入库")
    @PutMapping("/{id}")
    public Result<Void> update(@Parameter(description = "邮件配置ID") @PathVariable Long id,
                               @RequestBody MailConfigUpdateDTO dto) {
        mailConfigService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "分页查询邮件配置", description = "按provider/enabled可选过滤分页，password脱敏返回，不返回明文")
    @GetMapping
    public Result<Page<MailConfigVO>> page(@ParameterObject MailConfigPageQuery query) {
        return Result.success(mailConfigService.page(query));
    }

    @Operation(summary = "删除邮件配置")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@Parameter(description = "邮件配置ID") @PathVariable Long id) {
        mailConfigService.delete(id);
        return Result.success();
    }

    @Operation(summary = "更新邮件配置状态", description = "启用/禁用: 1启用 0禁用")
    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@Parameter(description = "邮件配置ID") @PathVariable Long id,
                                     @Parameter(description = "状态: 1启用 0禁用") @RequestParam Integer enabled) {
        mailConfigService.updateStatus(id, enabled);
        return Result.success();
    }

    @Operation(summary = "发送测试邮件", description = "根据指定配置动态构造SMTP发送一封测试邮件以验证配置正确性")
    @PostMapping("/{id}/test")
    public Result<Void> testSend(@Parameter(description = "邮件配置ID") @PathVariable Long id,
                                 @RequestBody @Valid MailTestDTO dto) {
        mailConfigService.testSend(id, dto.getTo());
        return Result.success();
    }
}
