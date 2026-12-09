package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.SessionFeedbackDTO;
import com.marketing.generator.entity.ChatMessage;
import com.marketing.generator.entity.ChatSession;
import com.marketing.generator.mapper.ChatMessageMapper;
import com.marketing.generator.mapper.ChatSessionMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@Tag(name = "客服会话管理")
@RestController
@RequestMapping("/api/chatbot/sessions")
@SecurityRequirement(name = "Bearer JWT")
public class ChatSessionController {

    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;

    public ChatSessionController(ChatSessionMapper chatSessionMapper,
                                 ChatMessageMapper chatMessageMapper) {
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
    }

    @Operation(summary = "当前用户会话列表（分页）")
    @GetMapping
    public Result<Page<ChatSession>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        Long userId = requireUserId();
        Page<ChatSession> page = new Page<>(current, size);
        // 按用户过滤，排除已结束会话(status=2)，按 updateTime 降序
        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<ChatSession>()
                .eq(ChatSession::getUserId, userId)
                .ne(ChatSession::getStatus, 2)
                .orderByDesc(ChatSession::getUpdateTime);
        return Result.success(chatSessionMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "指定会话的消息历史（分页）")
    @GetMapping("/{id}/messages")
    public Result<Page<ChatMessage>> messages(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        Long userId = requireUserId();
        verifyOwnership(id, userId);
        Page<ChatMessage> page = new Page<>(current, size);
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, id)
                .orderByAsc(ChatMessage::getId);
        return Result.success(chatMessageMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "会话反馈（满意度）")
    @PostMapping("/{id}/feedback")
    public Result<Void> feedback(@PathVariable Long id,
                                 @RequestBody @Valid SessionFeedbackDTO dto) {
        Long userId = requireUserId();
        verifyOwnership(id, userId);
        ChatSession update = new ChatSession();
        update.setId(id);
        update.setSatisfaction(dto.getSatisfaction());
        update.setIsHelpful(mapHelpful(dto.getSatisfaction()));
        if (dto.getReason() != null && !dto.getReason().isBlank()) {
            update.setTransferReason(dto.getReason());
        }
        update.setUpdateTime(LocalDateTime.now());
        chatSessionMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "转人工客服")
    @PostMapping("/{id}/transfer-human")
    public Result<Void> transferHuman(@PathVariable Long id) {
        Long userId = requireUserId();
        verifyOwnership(id, userId);
        ChatSession update = new ChatSession();
        update.setId(id);
        update.setStatus(3);
        update.setTransferredAt(LocalDateTime.now());
        update.setUpdateTime(LocalDateTime.now());
        chatSessionMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "删除会话及消息")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        Long userId = requireUserId();
        verifyOwnership(id, userId);
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, id));
        chatSessionMapper.deleteById(id);
        return Result.success();
    }

    private void verifyOwnership(Long sessionId, Long userId) {
        ChatSession session = chatSessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(404, "会话不存在");
        }
        if (!session.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权访问该会话");
        }
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private static Integer mapHelpful(Integer satisfaction) {
        if (satisfaction == null) {
            return null;
        }
        if (satisfaction > 0) {
            return 1;
        }
        if (satisfaction < 0) {
            return 0;
        }
        return null;
    }
}
