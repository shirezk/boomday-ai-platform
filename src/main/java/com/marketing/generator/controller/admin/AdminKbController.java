package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.ChatMessage;
import com.marketing.generator.entity.ChatSession;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.mapper.ChatMessageMapper;
import com.marketing.generator.mapper.ChatSessionMapper;
import com.marketing.generator.mapper.KbDocumentMapper;
import com.marketing.generator.mapper.KbSegmentMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "智能客服知识库管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/kb")
public class AdminKbController {

    private final KbDocumentMapper kbDocumentMapper;
    private final KbSegmentMapper kbSegmentMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final ChatMessageMapper chatMessageMapper;

    public AdminKbController(KbDocumentMapper kbDocumentMapper,
                              KbSegmentMapper kbSegmentMapper,
                              ChatSessionMapper chatSessionMapper,
                              ChatMessageMapper chatMessageMapper) {
        this.kbDocumentMapper = kbDocumentMapper;
        this.kbSegmentMapper = kbSegmentMapper;
        this.chatSessionMapper = chatSessionMapper;
        this.chatMessageMapper = chatMessageMapper;
    }

    @Operation(summary = "分页查询知识库文档", description = "管理员查看所有用户的知识库文档，支持按状态/用户筛选")
    @GetMapping("/documents")
    public Result<Page<KbDocument>> pageDocuments(@Parameter(description = "页码") @RequestParam(defaultValue = "1") Long current,
                                                    @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") Long size,
                                                    @Parameter(description = "索引状态: 1待处理 2处理中 3已索引 4失败") @RequestParam(required = false) Integer status,
                                                    @Parameter(description = "用户ID") @RequestParam(required = false) Long userId) {
        Page<KbDocument> page = new Page<>(current, size);
        LambdaQueryWrapper<KbDocument> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(KbDocument::getIndexStatus, status);
        }
        if (userId != null) {
            wrapper.eq(KbDocument::getUserId, userId);
        }
        wrapper.orderByDesc(KbDocument::getId);
        kbDocumentMapper.selectPage(page, wrapper);
        return Result.success(page);
    }

    @Operation(summary = "知识库文档详情", description = "返回文档信息及分段预览(前5段,内容截断)")
    @GetMapping("/documents/{id}")
    public Result<Map<String, Object>> documentDetail(@Parameter(description = "文档ID") @PathVariable Long id) {
        KbDocument document = kbDocumentMapper.selectById(id);
        if (document == null) {
            throw new BusinessException(404, "知识库文档不存在");
        }
        List<KbSegment> segments = kbSegmentMapper.selectList(new LambdaQueryWrapper<KbSegment>()
                .eq(KbSegment::getDocId, id)
                .orderByAsc(KbSegment::getSegmentIndex));
        List<Map<String, Object>> preview = segments.stream()
                .limit(5)
                .map(seg -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("id", seg.getId());
                    item.put("segmentIndex", seg.getSegmentIndex());
                    item.put("charCount", seg.getCharCount());
                    String content = seg.getContent();
                    item.put("contentPreview", content != null && content.length() > 200
                            ? content.substring(0, 200) + "..." : content);
                    return item;
                })
                .collect(Collectors.toList());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("document", document);
        result.put("segmentTotal", segments.size());
        result.put("segmentPreview", preview);
        return Result.success(result);
    }

    @Operation(summary = "删除知识库文档", description = "管理员删除任意用户的文档及其分段")
    @DeleteMapping("/documents/{id}")
    public Result<Void> deleteDocument(@Parameter(description = "文档ID") @PathVariable Long id) {
        KbDocument document = kbDocumentMapper.selectById(id);
        if (document == null) {
            throw new BusinessException(404, "知识库文档不存在");
        }
        kbSegmentMapper.delete(new LambdaQueryWrapper<KbSegment>().eq(KbSegment::getDocId, id));
        kbDocumentMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "触发重新索引", description = "将文档索引状态重置为待处理，触发异步索引链路")
    @PostMapping("/documents/{id}/reindex")
    public Result<Void> reindexDocument(@Parameter(description = "文档ID") @PathVariable Long id) {
        KbDocument document = kbDocumentMapper.selectById(id);
        if (document == null) {
            throw new BusinessException(404, "知识库文档不存在");
        }
        KbDocument update = new KbDocument();
        update.setId(id);
        update.setIndexStatus(1);
        update.setIndexError(null);
        update.setUpdateTime(LocalDateTime.now());
        kbDocumentMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "分页查询客服会话", description = "管理员查看所有用户的客服会话，支持转人工筛选")
    @GetMapping("/sessions")
    public Result<Page<ChatSession>> pageSessions(@Parameter(description = "页码") @RequestParam(defaultValue = "1") Long current,
                                                  @Parameter(description = "每页条数") @RequestParam(defaultValue = "10") Long size,
                                                  @Parameter(description = "是否转人工: true仅转人工 false仅未转人工") @RequestParam(required = false) Boolean transferredToHuman) {
        Page<ChatSession> page = new Page<>(current, size);
        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<>();
        if (transferredToHuman != null) {
            if (transferredToHuman) {
                wrapper.isNotNull(ChatSession::getTransferredAt);
            } else {
                wrapper.isNull(ChatSession::getTransferredAt);
            }
        }
        wrapper.orderByDesc(ChatSession::getId);
        chatSessionMapper.selectPage(page, wrapper);
        return Result.success(page);
    }

    @Operation(summary = "查询会话消息历史", description = "返回指定客服会话的全部消息")
    @GetMapping("/sessions/{id}/messages")
    public Result<List<ChatMessage>> sessionMessages(@Parameter(description = "会话ID") @PathVariable Long id) {
        ChatSession session = chatSessionMapper.selectById(id);
        if (session == null) {
            throw new BusinessException(404, "客服会话不存在");
        }
        List<ChatMessage> messages = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, id)
                .orderByAsc(ChatMessage::getId));
        return Result.success(messages);
    }

    @Operation(summary = "检索测试", description = "管理员以指定用户身份进行知识库检索测试(基于分段内容关键词匹配)")
    @PostMapping("/search-test")
    public Result<List<Map<String, Object>>> searchTest(@RequestBody Map<String, Object> body) {
        Object questionVal = body.get("question");
        if (questionVal == null || !StringUtils.hasText(String.valueOf(questionVal))) {
            throw new BusinessException(400, "question 不能为空");
        }
        String question = String.valueOf(questionVal);
        int topK = 5;
        Object topKVal = body.get("topK");
        if (topKVal instanceof Number) {
            topK = ((Number) topKVal).intValue();
        } else if (topKVal != null) {
            try {
                topK = Integer.parseInt(String.valueOf(topKVal));
            } catch (NumberFormatException ignored) {
            }
        }
        if (topK <= 0) {
            topK = 5;
        }

        LambdaQueryWrapper<KbSegment> segWrapper = new LambdaQueryWrapper<KbSegment>()
                .like(KbSegment::getContent, question)
                .orderByAsc(KbSegment::getId)
                .last("LIMIT " + topK);
        List<KbSegment> segments = kbSegmentMapper.selectList(segWrapper);
        if (segments.isEmpty()) {
            return Result.success(new ArrayList<>());
        }

        Long userId = null;
        Object userIdVal = body.get("userId");
        if (userIdVal instanceof Number) {
            userId = ((Number) userIdVal).longValue();
        } else if (userIdVal != null) {
            try {
                userId = Long.parseLong(String.valueOf(userIdVal));
            } catch (NumberFormatException ignored) {
            }
        }

        List<Long> docIds = segments.stream().map(KbSegment::getDocId).distinct().collect(Collectors.toList());
        LambdaQueryWrapper<KbDocument> docWrapper = new LambdaQueryWrapper<KbDocument>()
                .in(KbDocument::getId, docIds);
        if (userId != null) {
            docWrapper.eq(KbDocument::getUserId, userId);
        }
        List<KbDocument> docs = kbDocumentMapper.selectList(docWrapper);
        Map<Long, KbDocument> docMap = docs.stream()
                .collect(Collectors.toMap(KbDocument::getId, d -> d, (a, b) -> a));

        List<Map<String, Object>> results = new ArrayList<>();
        for (KbSegment seg : segments) {
            KbDocument doc = docMap.get(seg.getDocId());
            if (userId != null && doc == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("segmentId", seg.getId());
            item.put("docId", seg.getDocId());
            item.put("docTitle", doc != null ? doc.getTitle() : null);
            item.put("userId", doc != null ? doc.getUserId() : null);
            item.put("segmentIndex", seg.getSegmentIndex());
            String content = seg.getContent();
            item.put("content", content != null && content.length() > 500
                    ? content.substring(0, 500) + "..." : content);
            results.add(item);
        }
        return Result.success(results);
    }
}
