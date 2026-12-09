package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.mapper.KbDocumentMapper;
import com.marketing.generator.service.KbDocumentService;
import com.marketing.generator.service.KbSegmentService;
import com.marketing.generator.service.VectorStoreService;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class KbDocumentServiceImpl implements KbDocumentService {

    private final KbDocumentMapper kbDocumentMapper;
    private final KbSegmentService kbSegmentService;
    private final VectorStoreService vectorStoreService;
    private final StorageProperties storageProperties;

    public KbDocumentServiceImpl(KbDocumentMapper kbDocumentMapper,
                                 @Lazy KbSegmentService kbSegmentService,
                                 VectorStoreService vectorStoreService,
                                 StorageProperties storageProperties) {
        this.kbDocumentMapper = kbDocumentMapper;
        this.kbSegmentService = kbSegmentService;
        this.vectorStoreService = vectorStoreService;
        this.storageProperties = storageProperties;
    }

    @Override
    public KbDocument uploadDocument(MultipartFile file, Long userId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "上传文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName)) {
            throw new BusinessException(400, "文件名不能为空");
        }
        String docType = detectDocType(originalName);
        String ext = getExtension(originalName);
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        Path targetDir = Paths.get(storageProperties.getUploadDir(), "kb",
                String.valueOf(userId), datePath);
        Path targetPath = targetDir.resolve(fileName);
        try {
            Files.createDirectories(targetDir);
            file.transferTo(targetPath.toFile());
        } catch (IOException e) {
            throw new BusinessException(500, "文件保存失败: " + e.getMessage());
        }

        KbDocument entity = new KbDocument();
        entity.setUserId(userId);
        entity.setTitle(originalName);
        entity.setDocType(docType);
        entity.setFileUrl(targetPath.toString());
        entity.setFileSize((int) Math.min(file.getSize(), Integer.MAX_VALUE));
        entity.setIndexStatus(1);
        entity.setAuditStatus(1);
        entity.setStatus(1);
        entity.setSegmentCount(0);
        entity.setCreateTime(LocalDateTime.now());
        entity.setUpdateTime(LocalDateTime.now());
        kbDocumentMapper.insert(entity);
        return entity;
    }

    @Override
    @Async("videoTaskExecutor")
    public void parseDocument(Long docId) {
        KbDocument doc = kbDocumentMapper.selectById(docId);
        if (doc == null) {
            return;
        }
        try {
            KbDocument processing = new KbDocument();
            processing.setId(docId);
            processing.setIndexStatus(2);
            kbDocumentMapper.updateById(processing);

            String content = parseContent(doc.getFileUrl(), doc.getDocType());
            KbDocument update = new KbDocument();
            update.setId(docId);
            update.setContentText(content);
            kbDocumentMapper.updateById(update);
            log.info("文档[{}] 解析完成，文本长度 {}", docId, content.length());

            kbSegmentService.segmentDocument(docId);
        } catch (Exception e) {
            log.error("文档[{}] 解析失败", docId, e);
            markFailed(docId, "解析失败: " + e.getMessage());
        }
    }

    @Override
    public KbDocument getDocument(Long id, Long userId) {
        KbDocument doc = kbDocumentMapper.selectById(id);
        if (doc == null) {
            throw new BusinessException(404, "文档不存在");
        }
        if (!doc.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权访问该文档");
        }
        return doc;
    }

    @Override
    public Page<KbDocument> pageDocuments(Long userId, long current, long size, Integer indexStatus, String title) {
        Page<KbDocument> page = new Page<>(current, size);
        LambdaQueryWrapper<KbDocument> wrapper = new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getUserId, userId)
                .orderByDesc(KbDocument::getId);
        if (indexStatus != null) {
            wrapper.eq(KbDocument::getIndexStatus, indexStatus);
        }
        // 标题模糊搜索交给数据库执行，避免前端只过滤已加载的部分数据
        if (StringUtils.hasText(title)) {
            wrapper.like(KbDocument::getTitle, title.trim());
        }
        return kbDocumentMapper.selectPage(page, wrapper);
    }

    @Override
    public java.util.Map<String, Long> countByStatus(Long userId) {
        // 逐状态 count，保证统计覆盖该用户全部文档而不是当前分页
        Long total = kbDocumentMapper.selectCount(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getUserId, userId));
        Long indexed = kbDocumentMapper.selectCount(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getUserId, userId)
                .eq(KbDocument::getIndexStatus, 3));
        Long indexing = kbDocumentMapper.selectCount(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getUserId, userId)
                .in(KbDocument::getIndexStatus, 1, 2));
        Long failed = kbDocumentMapper.selectCount(new LambdaQueryWrapper<KbDocument>()
                .eq(KbDocument::getUserId, userId)
                .eq(KbDocument::getIndexStatus, 4));
        java.util.Map<String, Long> stats = new java.util.LinkedHashMap<>();
        stats.put("total", total == null ? 0L : total);
        stats.put("indexed", indexed == null ? 0L : indexed);
        stats.put("indexing", indexing == null ? 0L : indexing);
        stats.put("failed", failed == null ? 0L : failed);
        return stats;
    }

    @Override
    public List<KbSegment> previewSegments(Long docId, int limit) {
        return kbSegmentService.listByDocId(docId, limit);
    }

    @Override
    public void deleteDocument(Long id, Long userId) {
        KbDocument doc = getDocument(id, userId);
        try {
            vectorStoreService.deleteByDocumentId(id);
        } catch (Exception e) {
            log.warn("删除 Qdrant 向量失败 docId={}: {}", id, e.getMessage());
        }
        kbSegmentService.deleteByDocId(id);
        kbDocumentMapper.deleteById(id);
    }

    @Override
    public void reindexDocument(Long id, Long userId) {
        KbDocument doc = getDocument(id, userId);
        try {
            vectorStoreService.deleteByDocumentId(id);
        } catch (Exception e) {
            log.warn("清空旧向量失败 docId={}: {}", id, e.getMessage());
        }
        kbSegmentService.deleteByDocId(id);

        KbDocument reset = new KbDocument();
        reset.setId(id);
        reset.setIndexStatus(1);
        reset.setSegmentCount(0);
        reset.setIndexError(null);
        kbDocumentMapper.updateById(reset);

        if (StringUtils.hasText(doc.getContentText())) {
            kbSegmentService.segmentDocument(id);
        } else {
            parseDocument(id);
        }
    }

    private void markFailed(Long docId, String reason) {
        KbDocument update = new KbDocument();
        update.setId(docId);
        update.setIndexStatus(4);
        update.setIndexError(reason);
        kbDocumentMapper.updateById(update);
    }

    private String parseContent(String filePath, String docType) throws IOException {
        if (filePath == null) {
            throw new IOException("文件路径为空");
        }
        switch (docType) {
            case "pdf":
                return parsePdf(filePath);
            case "word":
                return parseWord(filePath);
            case "txt":
            case "markdown":
            default:
                return readFileWithEncodingDetection(filePath);
        }
    }

    private String parsePdf(String filePath) throws IOException {
        try (PDDocument doc = PDDocument.load(new File(filePath))) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(doc);
        }
    }

    /**
     * 读取文本文件，自动检测 UTF-8 / GBK 编码。
     * 优先尝试 UTF-8，若检测到乱码（替换字符）则回退到 GBK。
     */
    private String readFileWithEncodingDetection(String filePath) throws IOException {
        byte[] bytes = Files.readAllBytes(Paths.get(filePath));
        // 先尝试 UTF-8
        String utf8Content = new String(bytes, StandardCharsets.UTF_8);
        // 检测是否含 BOM
        if (bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF) {
            return utf8Content.substring(1);
        }
        // 若 UTF-8 解码无替换字符，认为编码正确
        if (!utf8Content.contains("\uFFFD")) {
            return utf8Content;
        }
        // 回退到 GBK
        return new String(bytes, java.nio.charset.Charset.forName("GBK"));
    }

    private String parseWord(String filePath) throws IOException {
        String lower = filePath.toLowerCase();
        if (lower.endsWith(".docx")) {
            try (XWPFDocument doc = new XWPFDocument(new FileInputStream(filePath));
                 XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                return extractor.getText();
            }
        } else {
            try (HWPFDocument doc = new HWPFDocument(new FileInputStream(filePath));
                 WordExtractor extractor = new WordExtractor(doc)) {
                return extractor.getText();
            }
        }
    }

    private static String detectDocType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".pdf")) return "pdf";
        if (lower.endsWith(".doc") || lower.endsWith(".docx")) return "word";
        if (lower.endsWith(".md") || lower.endsWith(".markdown")) return "markdown";
        return "txt";
    }

    private static String getExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "txt";
        }
        return filename.substring(idx + 1).toLowerCase();
    }
}
