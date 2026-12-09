package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.GlobalSearchResultVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.KbDocument;
import com.marketing.generator.entity.SysPrompt;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.KbDocumentMapper;
import com.marketing.generator.mapper.SysPromptMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 全局搜索：跨任务历史、知识库文档、提示词模板检索
 */
@Tag(name = "全局搜索")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/search")
public class SearchController {

    /** 单模块最大返回条数 */
    private static final int MAX_PER_MODULE = 20;

    private final GenTaskMapper genTaskMapper;
    private final KbDocumentMapper kbDocumentMapper;
    private final SysPromptMapper sysPromptMapper;

    public SearchController(GenTaskMapper genTaskMapper,
                            KbDocumentMapper kbDocumentMapper,
                            SysPromptMapper sysPromptMapper) {
        this.genTaskMapper = genTaskMapper;
        this.kbDocumentMapper = kbDocumentMapper;
        this.sysPromptMapper = sysPromptMapper;
    }

    @Operation(summary = "全局搜索", description = "按关键词搜索任务历史、知识库文档与提示词模板，返回分组结果")
    @GetMapping
    public Result<GlobalSearchResultVO> search(@RequestParam("keyword") String keyword) {
        GlobalSearchResultVO result = new GlobalSearchResultVO();
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return Result.success(result);
        }
        Long userId = SecurityUtil.currentUserId();

        // 任务历史：仅检索当前用户的任务，匹配平台/品牌/热点/用户输入
        if (userId != null) {
            LambdaQueryWrapper<GenTask> taskWrapper = new LambdaQueryWrapper<GenTask>()
                    .eq(GenTask::getUserId, userId)
                    .and(w -> w.like(GenTask::getPlatform, kw)
                            .or().like(GenTask::getBrand, kw)
                            .or().like(GenTask::getHotTopic, kw)
                            .or().like(GenTask::getUserPrompt, kw))
                    .orderByDesc(GenTask::getId)
                    .last("LIMIT " + MAX_PER_MODULE);
            List<GenTask> tasks = genTaskMapper.selectList(taskWrapper);
            for (GenTask t : tasks) {
                result.getTasks().add(new GlobalSearchResultVO.TaskItem(
                        t.getId(), t.getModule(), t.getTaskType(),
                        t.getPlatform(), t.getHotTopic(), t.getStatus(), t.getCreateTime()));
            }

            // 知识库文档：仅检索当前用户文档，匹配标题
            LambdaQueryWrapper<KbDocument> docWrapper = new LambdaQueryWrapper<KbDocument>()
                    .eq(KbDocument::getUserId, userId)
                    .like(KbDocument::getTitle, kw)
                    .orderByDesc(KbDocument::getId)
                    .last("LIMIT " + MAX_PER_MODULE);
            List<KbDocument> docs = kbDocumentMapper.selectList(docWrapper);
            for (KbDocument d : docs) {
                result.getDocuments().add(new GlobalSearchResultVO.DocumentItem(
                        d.getId(), d.getTitle(), d.getDocType(), d.getSourceUrl(), d.getCreateTime()));
            }
        }

        // 提示词模板：全局启用模板，匹配名称/编码/平台/模块
        LambdaQueryWrapper<SysPrompt> promptWrapper = new LambdaQueryWrapper<SysPrompt>()
                .eq(SysPrompt::getEnabled, 1)
                .and(w -> w.like(SysPrompt::getName, kw)
                        .or().like(SysPrompt::getCode, kw)
                        .or().like(SysPrompt::getPlatform, kw)
                        .or().like(SysPrompt::getModule, kw))
                .orderByDesc(SysPrompt::getId)
                .last("LIMIT " + MAX_PER_MODULE);
        List<SysPrompt> prompts = sysPromptMapper.selectList(promptWrapper);
        for (SysPrompt p : prompts) {
            result.getTemplates().add(new GlobalSearchResultVO.TemplateItem(
                    p.getId(), p.getCode(), p.getName(), p.getPlatform(), p.getModule(), p.getPromptType()));
        }

        return Result.success(result);
    }
}
