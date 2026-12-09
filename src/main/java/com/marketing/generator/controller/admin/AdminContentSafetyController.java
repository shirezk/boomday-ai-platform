package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.ContentReport;
import com.marketing.generator.entity.SensitiveWord;
import com.marketing.generator.entity.SysAdmin;
import com.marketing.generator.mapper.ContentReportMapper;
import com.marketing.generator.mapper.SensitiveWordMapper;
import com.marketing.generator.mapper.SysAdminMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.dao.DuplicateKeyException;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 内容安全管理
 */
@Tag(name = "管理后台-内容安全")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/content-safety")
public class AdminContentSafetyController {

    private final SensitiveWordMapper sensitiveWordMapper;
    private final ContentReportMapper contentReportMapper;
    private final SysAdminMapper sysAdminMapper;

    public AdminContentSafetyController(SensitiveWordMapper sensitiveWordMapper,
                                        ContentReportMapper contentReportMapper,
                                        SysAdminMapper sysAdminMapper) {
        this.sensitiveWordMapper = sensitiveWordMapper;
        this.contentReportMapper = contentReportMapper;
        this.sysAdminMapper = sysAdminMapper;
    }

    /* ============================================================
     * 敏感词
     * ========================================================== */

    @Operation(summary = "敏感词列表", description = "支持分类、关键字、启用状态筛选")
    @GetMapping("/sensitive-words")
    public Result<List<SensitiveWord>> sensitiveWords(
            @Parameter(description = "分类") @RequestParam(required = false) String category,
            @Parameter(description = "关键字") @RequestParam(required = false) String keyword,
            @Parameter(description = "启用状态: 1启用 0禁用") @RequestParam(required = false) Integer enabled) {
        LambdaQueryWrapper<SensitiveWord> wrapper = new LambdaQueryWrapper<>();
        if (category != null && !category.isEmpty()) {
            wrapper.eq(SensitiveWord::getCategory, category);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.like(SensitiveWord::getWord, keyword);
        }
        if (enabled != null) {
            wrapper.eq(SensitiveWord::getEnabled, enabled);
        }
        wrapper.orderByDesc(SensitiveWord::getCreateTime);
        List<SensitiveWord> list = sensitiveWordMapper.selectList(wrapper);
        return Result.success(list != null ? list : new ArrayList<>());
    }

    @Operation(summary = "添加敏感词", description = "新增一个敏感词")
    @PostMapping("/sensitive-words")
    public Result<Void> addSensitiveWord(@RequestBody SensitiveWord body) {
        if (body.getWord() == null || body.getWord().trim().isEmpty()) {
            throw new BusinessException(400, "敏感词不能为空");
        }
        body.setId(null);
        body.setWord(body.getWord().trim());
        if (body.getCategory() == null || body.getCategory().isEmpty()) {
            body.setCategory("general");
        }
        if (body.getLevel() == null || body.getLevel().isEmpty()) {
            body.setLevel("warning");
        }
        if (body.getEnabled() == null) {
            body.setEnabled(1);
        }
        try {
            sensitiveWordMapper.insert(body);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(400, "敏感词已存在: " + body.getWord());
        }
        return Result.success();
    }

    @Operation(summary = "编辑敏感词", description = "更新敏感词内容、分类、级别与启用状态")
    @PutMapping("/sensitive-words/{id}")
    public Result<Void> updateSensitiveWord(@Parameter(description = "敏感词ID") @PathVariable Long id,
                                            @RequestBody SensitiveWord body) {
        SensitiveWord existing = sensitiveWordMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "敏感词不存在");
        }
        if (body.getWord() != null && !body.getWord().trim().isEmpty()) {
            existing.setWord(body.getWord().trim());
        }
        if (body.getCategory() != null && !body.getCategory().isEmpty()) {
            existing.setCategory(body.getCategory());
        }
        if (body.getLevel() != null && !body.getLevel().isEmpty()) {
            existing.setLevel(body.getLevel());
        }
        if (body.getEnabled() != null) {
            existing.setEnabled(body.getEnabled());
        }
        try {
            sensitiveWordMapper.updateById(existing);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(400, "敏感词已存在: " + existing.getWord());
        }
        return Result.success();
    }

    @Operation(summary = "启停敏感词", description = "enabled: 1启用 0禁用")
    @PatchMapping("/sensitive-words/{id}/enabled")
    public Result<Void> toggleSensitiveWord(@Parameter(description = "敏感词ID") @PathVariable Long id,
                                            @Parameter(description = "启用状态") @RequestParam Integer enabled) {
        SensitiveWord existing = sensitiveWordMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "敏感词不存在");
        }
        SensitiveWord update = new SensitiveWord();
        update.setId(id);
        update.setEnabled(enabled != null && enabled == 1 ? 1 : 0);
        sensitiveWordMapper.updateById(update);
        return Result.success();
    }

    @Operation(summary = "批量导入敏感词", description = "支持换行或逗号分隔的文本，重复词自动跳过")
    @PostMapping("/sensitive-words/batch-import")
    public Result<Map<String, Object>> batchImport(@RequestBody Map<String, Object> body) {
        Set<String> words = new LinkedHashSet<>();
        Object raw = body == null ? null : body.get("words");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    words.add(item.toString().trim());
                }
            }
        } else if (raw != null) {
            for (String part : raw.toString().split("[\\r\\n,，;；]+")) {
                words.add(part.trim());
            }
        }
        words.remove("");
        if (words.isEmpty()) {
            throw new BusinessException(400, "请填写需要导入的敏感词");
        }
        String category = body.get("category") == null ? "general" : body.get("category").toString();
        String level = body.get("level") == null ? "warning" : body.get("level").toString();

        List<SensitiveWord> existing = sensitiveWordMapper.selectList(
                new LambdaQueryWrapper<SensitiveWord>().in(SensitiveWord::getWord, words));
        Set<String> existingWords = new LinkedHashSet<>();
        for (SensitiveWord word : existing) {
            existingWords.add(word.getWord());
        }
        int imported = 0;
        int skipped = 0;
        for (String word : words) {
            if (existingWords.contains(word)) {
                skipped++;
                continue;
            }
            SensitiveWord entity = new SensitiveWord();
            entity.setWord(word);
            entity.setCategory(category);
            entity.setLevel(level);
            entity.setEnabled(1);
            try {
                sensitiveWordMapper.insert(entity);
                imported++;
            } catch (DuplicateKeyException e) {
                skipped++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", imported);
        result.put("skipped", skipped);
        result.put("total", words.size());
        return Result.success(result);
    }

    @Operation(summary = "删除敏感词", description = "根据ID删除敏感词")
    @DeleteMapping("/sensitive-words/{id}")
    public Result<Void> deleteSensitiveWord(@Parameter(description = "敏感词ID") @PathVariable Long id) {
        sensitiveWordMapper.deleteById(id);
        return Result.success();
    }

    /* ============================================================
     * 举报（数据库持久化）
     * ========================================================== */

    @Operation(summary = "举报列表分页", description = "支持状态、目标类型与关键字筛选")
    @GetMapping("/reports")
    public Result<Page<ContentReport>> reports(
            @Parameter(description = "状态: pending/resolved/rejected") @RequestParam(required = false) String status,
            @Parameter(description = "目标类型") @RequestParam(required = false) String targetType,
            @Parameter(description = "关键字: 举报人或原因") @RequestParam(required = false) String keyword,
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "10") long size) {
        LambdaQueryWrapper<ContentReport> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isEmpty()) {
            wrapper.eq(ContentReport::getStatus, status);
        }
        if (targetType != null && !targetType.isEmpty()) {
            wrapper.eq(ContentReport::getTargetType, targetType);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(ContentReport::getReporter, keyword)
                    .or().like(ContentReport::getReason, keyword)
                    .or().like(ContentReport::getTargetId, keyword));
        }
        wrapper.orderByDesc(ContentReport::getCreateTime);
        return Result.success(contentReportMapper.selectPage(new Page<>(page, size), wrapper));
    }

    @Operation(summary = "举报统计", description = "返回各状态举报数量")
    @GetMapping("/reports/stats")
    public Result<Map<String, Object>> reportStats() {
        List<ContentReport> all = contentReportMapper.selectList(null);
        long pending = 0;
        long resolved = 0;
        long rejected = 0;
        for (ContentReport report : all) {
            if ("pending".equals(report.getStatus())) {
                pending++;
            } else if ("resolved".equals(report.getStatus())) {
                resolved++;
            } else if ("rejected".equals(report.getStatus())) {
                rejected++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pending", pending);
        result.put("resolved", resolved);
        result.put("rejected", rejected);
        result.put("total", (long) all.size());
        return Result.success(result);
    }

    @Operation(summary = "处理举报", description = "更新举报状态并记录处理人、备注与时间")
    @PutMapping("/reports/{id}/handle")
    public Result<Void> handleReport(
            @Parameter(description = "举报ID") @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        ContentReport report = contentReportMapper.selectById(id);
        if (report == null) {
            throw new BusinessException(404, "举报不存在");
        }
        String status = body.get("status") != null ? body.get("status").toString() : "resolved";
        if (!"resolved".equals(status) && !"rejected".equals(status) && !"pending".equals(status)) {
            throw new BusinessException(400, "处理状态仅支持 resolved/rejected/pending");
        }
        Long adminId = SecurityUtil.currentUserId();
        SysAdmin admin = adminId == null ? null : sysAdminMapper.selectById(adminId);
        ContentReport update = new ContentReport();
        update.setId(id);
        update.setStatus(status);
        update.setHandlerId(adminId);
        update.setHandlerName(admin == null ? null
                : (admin.getNickname() != null && !admin.getNickname().isBlank()
                    ? admin.getNickname() : admin.getUsername()));
        update.setHandleRemark(body.get("handleRemark") == null ? null : body.get("handleRemark").toString());
        update.setHandledAt("pending".equals(status) ? null : LocalDateTime.now());
        update.setUpdateTime(LocalDateTime.now());
        contentReportMapper.updateById(update);
        return Result.success();
    }
}
