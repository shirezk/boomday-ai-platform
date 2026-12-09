package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.CaseEmbedding;
import com.marketing.generator.entity.CaseLibrary;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.GenTaskResult;
import com.marketing.generator.integration.ZhipuEmbeddingClient;
import com.marketing.generator.mapper.CaseEmbeddingMapper;
import com.marketing.generator.mapper.CaseLibraryMapper;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.GenTaskResultMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@Tag(name = "案例库CMS")
@RestController
@RequestMapping("/api/admin/cases-cms")
@SecurityRequirement(name = "Bearer JWT")
public class AdminCaseCmsController {

    private final CaseLibraryMapper caseLibraryMapper;
    private final GenTaskMapper genTaskMapper;
    private final GenTaskResultMapper genTaskResultMapper;
    private final CaseEmbeddingMapper caseEmbeddingMapper;
    private final ZhipuEmbeddingClient zhipuEmbeddingClient;

    public AdminCaseCmsController(CaseLibraryMapper caseLibraryMapper,
                                  GenTaskMapper genTaskMapper,
                                  GenTaskResultMapper genTaskResultMapper,
                                  CaseEmbeddingMapper caseEmbeddingMapper,
                                  ZhipuEmbeddingClient zhipuEmbeddingClient) {
        this.caseLibraryMapper = caseLibraryMapper;
        this.genTaskMapper = genTaskMapper;
        this.genTaskResultMapper = genTaskResultMapper;
        this.caseEmbeddingMapper = caseEmbeddingMapper;
        this.zhipuEmbeddingClient = zhipuEmbeddingClient;
    }

    @Operation(summary = "创建案例")
    @PostMapping
    public Result<Long> create(@RequestBody CaseLibrary dto) {
        if (dto.getPlatform() == null || dto.getTitle() == null) {
            throw new BusinessException(400, "平台和标题不能为空");
        }
        if (dto.getEnabled() == null) dto.setEnabled(1);
        caseLibraryMapper.insert(dto);
        refreshEmbedding(dto.getId(), dto.getTitle(), dto.getContent());
        return Result.success(dto.getId());
    }

    @Operation(summary = "更新案例")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody CaseLibrary dto) {
        dto.setId(id);
        caseLibraryMapper.updateById(dto);
        CaseLibrary saved = caseLibraryMapper.selectById(id);
        if (saved != null) {
            refreshEmbedding(id, saved.getTitle(), saved.getContent());
        }
        return Result.success();
    }

    @Operation(summary = "从任务转为案例")
    @PostMapping("/from-task/{taskId}")
    public Result<Long> convertFromTask(@PathVariable Long taskId) {
        GenTask task = genTaskMapper.selectById(taskId);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        List<GenTaskResult> results = genTaskResultMapper.selectList(
                new LambdaQueryWrapper<GenTaskResult>()
                        .eq(GenTaskResult::getTaskId, taskId)
                        .eq(GenTaskResult::getResultType, "text"));
        String content = results.isEmpty() ? "" : results.get(0).getContent();

        String brand = dedupBrand(task.getBrand());

        CaseLibrary caseEntity = new CaseLibrary();
        caseEntity.setPlatform(task.getPlatform());
        caseEntity.setBrand(brand);
        caseEntity.setTitle(brand + " - " + task.getPlatform() + " 案例");
        caseEntity.setContent(content);
        caseEntity.setSourceTaskId(taskId);
        caseEntity.setEnabled(1);
        caseLibraryMapper.insert(caseEntity);
        refreshEmbedding(caseEntity.getId(), caseEntity.getTitle(), caseEntity.getContent());
        return Result.success(caseEntity.getId());
    }

    /**
     * 重新生成案例向量：删除旧向量后写入新向量。
     * 向量生成失败不阻断案例保存，仅记录日志（检索时会退化为关键词匹配）。
     */
    private void refreshEmbedding(Long caseId, String title, String content) {
        if (caseId == null || (title == null && content == null)) {
            return;
        }
        try {
            List<Float> vector = zhipuEmbeddingClient.embed(
                    (title == null ? "" : title) + (content == null ? "" : content));
            if (vector == null || vector.isEmpty()) {
                log.warn("案例向量为空，跳过写入: caseId={}", caseId);
                return;
            }
            caseEmbeddingMapper.delete(new LambdaQueryWrapper<CaseEmbedding>()
                    .eq(CaseEmbedding::getCaseId, caseId));
            CaseEmbedding embedding = new CaseEmbedding();
            embedding.setCaseId(caseId);
            embedding.setEmbedding(JSONUtil.toJsonStr(vector));
            caseEmbeddingMapper.insert(embedding);
        } catch (Exception e) {
            log.warn("案例向量生成失败: caseId={}, error={}", caseId, e.getMessage());
        }
    }

    private String dedupBrand(String brand) {
        if (brand == null || brand.isBlank()) return "";
        String s = brand.trim();
        if (s.length() <= 2) return s;
        int half = s.length() / 2;
        if (s.length() % 2 == 0 && s.substring(0, half).equals(s.substring(half))) {
            return s.substring(0, half);
        }
        return s;
    }

    @Operation(summary = "切换案例展示状态")
    @PatchMapping("/{id}/enabled")
    public Result<Void> toggleEnabled(@PathVariable Long id, @RequestParam Integer enabled) {
        CaseLibrary update = new CaseLibrary();
        update.setId(id);
        update.setEnabled(enabled);
        caseLibraryMapper.updateById(update);
        return Result.success();
    }
}
