package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.KbSegment;
import com.marketing.generator.mapper.KbDocumentMapper;
import com.marketing.generator.mapper.KbSegmentMapper;
import com.marketing.generator.service.KbIndexService;
import com.marketing.generator.service.KbSegmentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class KbSegmentServiceImpl implements KbSegmentService {

    private static final int MAX_SEGMENT_SIZE = 500;
    private static final int OVERLAP = 50;

    private final KbSegmentMapper kbSegmentMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final KbIndexService kbIndexService;

    public KbSegmentServiceImpl(KbSegmentMapper kbSegmentMapper,
                                KbDocumentMapper kbDocumentMapper,
                                @Lazy KbIndexService kbIndexService) {
        this.kbSegmentMapper = kbSegmentMapper;
        this.kbDocumentMapper = kbDocumentMapper;
        this.kbIndexService = kbIndexService;
    }

    @Override
    @Async("videoTaskExecutor")
    public void segmentDocument(Long docId) {
        try {
            KbDocument doc = kbDocumentMapper.selectById(docId);
            if (doc == null || doc.getContentText() == null || doc.getContentText().isBlank()) {
                markFailed(docId, "文档内容为空，无法分段");
                return;
            }
            List<String> chunks = splitText(doc.getContentText(), MAX_SEGMENT_SIZE, OVERLAP);

            kbSegmentMapper.delete(new LambdaQueryWrapper<KbSegment>()
                    .eq(KbSegment::getDocId, docId));

            LocalDateTime now = LocalDateTime.now();
            for (int i = 0; i < chunks.size(); i++) {
                KbSegment seg = new KbSegment();
                seg.setDocId(docId);
                seg.setSegmentIndex(i);
                seg.setContent(chunks.get(i));
                seg.setCharCount(chunks.get(i).length());
                seg.setCreateTime(now);
                kbSegmentMapper.insert(seg);
            }

            KbDocument update = new KbDocument();
            update.setId(docId);
            update.setSegmentCount(chunks.size());
            kbDocumentMapper.updateById(update);
            log.info("文档[{}] 分段完成，共 {} 段", docId, chunks.size());

            kbIndexService.indexDocument(docId);
        } catch (Exception e) {
            log.error("文档[{}] 分段失败", docId, e);
            markFailed(docId, "分段失败: " + e.getMessage());
        }
    }

    @Override
    public List<KbSegment> listByDocId(Long docId, int limit) {
        LambdaQueryWrapper<KbSegment> wrapper = new LambdaQueryWrapper<KbSegment>()
                .eq(KbSegment::getDocId, docId)
                .orderByAsc(KbSegment::getSegmentIndex);
        if (limit > 0) {
            wrapper.last("LIMIT " + limit);
        }
        return kbSegmentMapper.selectList(wrapper);
    }

    @Override
    public void deleteByDocId(Long docId) {
        kbSegmentMapper.delete(new LambdaQueryWrapper<KbSegment>()
                .eq(KbSegment::getDocId, docId));
    }

    private void markFailed(Long docId, String reason) {
        KbDocument update = new KbDocument();
        update.setId(docId);
        update.setIndexStatus(4);
        update.setIndexError(reason);
        kbDocumentMapper.updateById(update);
    }

    /**
     * 按段落符切分，超长段落按 maxSize 滑窗再切（保留 overlap 重叠），
     * 过短段落合并到上一段。
     */
    static List<String> splitText(String text, int maxSize, int overlap) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return result;
        }
        String[] paragraphs = text.split("\n\n+");
        StringBuilder buffer = new StringBuilder();
        for (String raw : paragraphs) {
            String para = raw.trim();
            if (para.isEmpty()) {
                continue;
            }
            if (para.length() > maxSize) {
                if (buffer.length() > 0) {
                    result.add(buffer.toString());
                    buffer.setLength(0);
                }
                int step = Math.max(1, maxSize - overlap);
                for (int start = 0; start < para.length(); start += step) {
                    int end = Math.min(start + maxSize, para.length());
                    result.add(para.substring(start, end));
                    if (end >= para.length()) {
                        break;
                    }
                }
            } else if (buffer.length() + para.length() + 2 > maxSize) {
                if (buffer.length() > 0) {
                    result.add(buffer.toString());
                    buffer.setLength(0);
                }
                buffer.append(para);
            } else {
                if (buffer.length() > 0) {
                    buffer.append("\n\n");
                }
                buffer.append(para);
            }
        }
        if (buffer.length() > 0) {
            result.add(buffer.toString());
        }
        return result;
    }
}
