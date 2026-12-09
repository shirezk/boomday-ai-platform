package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.KbSearchTestRequest;
import com.marketing.generator.dto.KbSegmentVO;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.service.KbDocumentService;
import com.marketing.generator.service.RAGRetrievalService;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "知识库管理")
@RestController
@RequestMapping("/api/chatbot/kb")
@SecurityRequirement(name = "Bearer JWT")
public class KbManageController {

    private final KbDocumentService kbDocumentService;
    private final RAGRetrievalService ragRetrievalService;

    public KbManageController(KbDocumentService kbDocumentService,
                             RAGRetrievalService ragRetrievalService) {
        this.kbDocumentService = kbDocumentService;
        this.ragRetrievalService = ragRetrievalService;
    }

    @Operation(summary = "上传文档", description = "上传后异步触发 解析→分段→索引 链路")
    @PostMapping("/upload")
    public Result<Long> upload(@RequestParam("file") MultipartFile file) {
        Long userId = requireUserId();
        KbDocument doc = kbDocumentService.uploadDocument(file, userId);
        kbDocumentService.parseDocument(doc.getId());
        return Result.success(doc.getId());
    }

    @Operation(summary = "文档分页列表")
    @GetMapping("/documents")
    public Result<Page<KbDocument>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String title) {
        Long userId = requireUserId();
        return Result.success(kbDocumentService.pageDocuments(userId, current, size, status, title));
    }

    @Operation(summary = "文档状态统计", description = "按当前用户全量文档统计各索引状态数量")
    @GetMapping("/documents/stats")
    public Result<Map<String, Long>> stats() {
        Long userId = requireUserId();
        return Result.success(kbDocumentService.countByStatus(userId));
    }

    @Operation(summary = "文档详情（含前 5 段预览）")
    @GetMapping("/documents/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        Long userId = requireUserId();
        KbDocument doc = kbDocumentService.getDocument(id, userId);
        List<KbSegment> segments = kbDocumentService.previewSegments(id, 5);
        Map<String, Object> result = new HashMap<>();
        result.put("document", doc);
        result.put("segments", segments);
        return Result.success(result);
    }

    @Operation(summary = "删除文档（含分段与向量）")
    @DeleteMapping("/documents/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        Long userId = requireUserId();
        kbDocumentService.deleteDocument(id, userId);
        return Result.success();
    }

    @Operation(summary = "重新索引文档")
    @PostMapping("/documents/{id}/reindex")
    public Result<Void> reindex(@PathVariable Long id) {
        Long userId = requireUserId();
        kbDocumentService.reindexDocument(id, userId);
        return Result.success();
    }

    @Operation(summary = "检索测试", description = "返回 Top-K 分段及相似度")
    @PostMapping("/search-test")
    public Result<List<KbSegmentVO>> searchTest(@RequestBody @Valid KbSearchTestRequest req) {
        Long userId = requireUserId();
        int topK = req.getTopK() == null ? 5 : req.getTopK();
        List<KbSegment> segments = ragRetrievalService.retrieve(req.getQuestion(), userId, topK);
        List<KbSegmentVO> voList = segments.stream()
                .map(KbManageController::toVO)
                .collect(Collectors.toList());
        return Result.success(voList);
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private static KbSegmentVO toVO(KbSegment seg) {
        String preview = seg.getContent();
        if (preview != null && preview.length() > 200) {
            preview = preview.substring(0, 200) + "...";
        }
        return new KbSegmentVO(
                seg.getId(),
                seg.getDocId(),
                seg.getDocTitle(),
                seg.getSegmentIndex(),
                preview,
                seg.getCharCount(),
                seg.getScore()
        );
    }
}
