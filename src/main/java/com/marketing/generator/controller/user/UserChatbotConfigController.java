package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.service.UserChatbotConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * C 端客服配置读写。
 */
@Tag(name = "客服配置")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/chatbot/config")
public class UserChatbotConfigController {

    private final UserChatbotConfigService configService;

    public UserChatbotConfigController(UserChatbotConfigService configService) {
        this.configService = configService;
    }

    @Operation(summary = "读取客服配置", description = "无配置时返回空对象，前端使用默认值")
    @GetMapping
    public Result<Map<String, Object>> get() {
        return Result.success(configService.get(SecurityUtil.currentUserId()));
    }

    @Operation(summary = "保存客服配置")
    @PutMapping
    public Result<Void> save(@RequestBody Map<String, Object> body) {
        configService.save(SecurityUtil.currentUserId(), body);
        return Result.success();
    }
}
