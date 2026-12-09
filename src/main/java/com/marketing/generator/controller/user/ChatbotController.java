package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.ChatRequestDTO;
import com.marketing.generator.service.ChatbotService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PointsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "智能客服对话")
@RestController
@RequestMapping("/api/chatbot")
@SecurityRequirement(name = "Bearer JWT")
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final FeaturePointsService featurePointsService;
    private final PointsService pointsService;
    private final GenTaskService genTaskService;

    public ChatbotController(ChatbotService chatbotService,
                             FeaturePointsService featurePointsService,
                             PointsService pointsService,
                             GenTaskService genTaskService) {
        this.chatbotService = chatbotService;
        this.featurePointsService = featurePointsService;
        this.pointsService = pointsService;
        this.genTaskService = genTaskService;
    }

    @Operation(summary = "SSE 流式对话", description = "检索知识库并流式返回回答（event: delta/sources/done）")
    @PostMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(@RequestBody @Valid ChatRequestDTO dto) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        int chatCost = featurePointsService.getCost("chatbot_chat");
        int actualCost = 0;
        if (chatCost > 0) {
            actualCost = pointsService.deductWithActual(userId, chatCost, null, null, "智能对话", "chatbot");
        }
        Long taskId = genTaskService.createTask(userId, "chatbot", "chat", "chatbot_chat", "智能对话");
        try {
            return chatbotService.chat(dto, userId, taskId);
        } catch (RuntimeException e) {
            // 对话初始化失败：按实扣积分退款，并把任务标记为失败终态
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, "chatbot");
            }
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        }
    }
}
