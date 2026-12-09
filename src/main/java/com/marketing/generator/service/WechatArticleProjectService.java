package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.WechatArticleProject;
import com.marketing.generator.mapper.WechatArticleProjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 公众号文章项目：保存选题、正文、排版配置与封面，支持随时打开继续编辑。
 */
@Slf4j
@Service
public class WechatArticleProjectService {

    private static final int MAX_LIST_SIZE = 50;
    private static final int MAX_STEP = 3;
    private static final int MAX_TITLE = 255;
    private static final int MAX_BRAND = 255;
    private static final int MAX_TOPIC = 500;
    private static final int MAX_TARGET_USER = 255;
    private static final int MAX_CATEGORY = 64;
    private static final int MAX_ACCOUNT_TYPE = 32;
    private static final int MAX_PERSONA = 64;
    private static final int MAX_EMOTION_LEVEL = 32;
    private static final int MAX_LAYOUT_THEME = 32;
    private static final int MAX_HEADING_STYLE = 8;
    private static final int MAX_LLM_MODEL = 64;
    private static final Set<String> STATUSES = Set.of("DRAFT", "COMPLETED");

    private final WechatArticleProjectMapper projectMapper;

    public WechatArticleProjectService(WechatArticleProjectMapper projectMapper) {
        this.projectMapper = projectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(Long userId, Map<String, Object> body) {
        WechatArticleProject project = new WechatArticleProject();
        project.setUserId(userId);
        applyBody(project, body);
        if (project.getStatus() == null) {
            project.setStatus("DRAFT");
        }
        if (project.getActiveStep() == null) {
            project.setActiveStep(0);
        }
        LocalDateTime now = LocalDateTime.now();
        project.setCreateTime(now);
        project.setUpdateTime(now);
        try {
            projectMapper.insert(project);
        } catch (Exception e) {
            log.error("保存公众号文章失败 userId={}", userId, e);
            throw saveError(e);
        }
        return detail(userId, project.getId());
    }

    public List<Map<String, Object>> list(Long userId) {
        List<WechatArticleProject> projects = projectMapper.selectList(
                new LambdaQueryWrapper<WechatArticleProject>()
                        .eq(WechatArticleProject::getUserId, userId)
                        .orderByDesc(WechatArticleProject::getUpdateTime)
                        .orderByDesc(WechatArticleProject::getId)
                        .last("LIMIT " + MAX_LIST_SIZE));
        List<Map<String, Object>> result = new ArrayList<>();
        for (WechatArticleProject project : projects) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", project.getId());
            item.put("title", fallbackTitle(project.getTitle(), project.getTopic()));
            item.put("brand", project.getBrand());
            item.put("topic", project.getTopic());
            item.put("category", project.getCategory());
            item.put("status", project.getStatus() == null ? "DRAFT" : project.getStatus());
            item.put("activeStep", project.getActiveStep() == null ? 0 : project.getActiveStep());
            item.put("coverUrl", firstCover(project.getCoverImagesJson()));
            item.put("createTime", project.getCreateTime());
            item.put("updateTime", project.getUpdateTime());
            result.add(item);
        }
        return result;
    }

    public Map<String, Object> detail(Long userId, Long projectId) {
        WechatArticleProject project = requireOwned(projectId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", project.getId());
        result.put("title", project.getTitle());
        result.put("brand", project.getBrand());
        result.put("topic", project.getTopic());
        result.put("targetUser", project.getTargetUser());
        result.put("category", project.getCategory());
        result.put("accountType", project.getAccountType());
        result.put("persona", project.getPersona());
        result.put("emotionLevel", project.getEmotionLevel());
        result.put("hardInfo", project.getHardInfo());
        result.put("wordCount", project.getWordCount());
        result.put("body", project.getBody());
        result.put("brief", parseJson(project.getBriefJson(), false));
        result.put("outline", parseJson(project.getOutlineJson(), true));
        result.put("layoutTheme", project.getLayoutTheme());
        result.put("headingStyle", project.getHeadingStyle());
        result.put("coverImages", parseJson(project.getCoverImagesJson(), true));
        result.put("coverPrompt", project.getCoverPrompt());
        result.put("llmModel", project.getLlmModel());
        result.put("activeStep", project.getActiveStep() == null ? 0 : project.getActiveStep());
        result.put("status", project.getStatus() == null ? "DRAFT" : project.getStatus());
        result.put("createTime", project.getCreateTime());
        result.put("updateTime", project.getUpdateTime());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long userId, Long projectId, Map<String, Object> body) {
        requireOwned(projectId, userId);
        WechatArticleProject update = new WechatArticleProject();
        update.setId(projectId);
        applyBody(update, body);
        update.setUpdateTime(LocalDateTime.now());
        try {
            projectMapper.updateById(update);
        } catch (Exception e) {
            log.error("更新公众号文章失败 userId={}, projectId={}", userId, projectId, e);
            throw saveError(e);
        }
        return detail(userId, projectId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long projectId) {
        requireOwned(projectId, userId);
        projectMapper.deleteById(projectId);
    }

    private WechatArticleProject requireOwned(Long projectId, Long userId) {
        if (projectId == null) {
            throw new BusinessException(400, "项目ID不能为空");
        }
        WechatArticleProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(404, "项目不存在");
        }
        if (!project.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权访问该项目");
        }
        return project;
    }

    private void applyBody(WechatArticleProject project, Map<String, Object> body) {
        if (body == null) {
            return;
        }
        if (body.containsKey("title")) {
            project.setTitle(text(body.get("title"), MAX_TITLE));
        }
        if (body.containsKey("brand")) {
            project.setBrand(text(body.get("brand"), MAX_BRAND));
        }
        if (body.containsKey("topic")) {
            project.setTopic(text(body.get("topic"), MAX_TOPIC));
        }
        if (body.containsKey("targetUser")) {
            project.setTargetUser(text(body.get("targetUser"), MAX_TARGET_USER));
        }
        if (body.containsKey("category")) {
            project.setCategory(text(body.get("category"), MAX_CATEGORY));
        }
        if (body.containsKey("accountType")) {
            project.setAccountType(text(body.get("accountType"), MAX_ACCOUNT_TYPE));
        }
        if (body.containsKey("persona")) {
            project.setPersona(text(body.get("persona"), MAX_PERSONA));
        }
        if (body.containsKey("emotionLevel")) {
            project.setEmotionLevel(text(body.get("emotionLevel"), MAX_EMOTION_LEVEL));
        }
        if (body.containsKey("hardInfo")) {
            project.setHardInfo(text(body.get("hardInfo")));
        }
        if (body.containsKey("wordCount")) {
            project.setWordCount(integer(body.get("wordCount")));
        }
        if (body.containsKey("body")) {
            project.setBody(text(body.get("body")));
        }
        if (body.containsKey("brief")) {
            project.setBriefJson(toJson(body.get("brief")));
        }
        if (body.containsKey("outline")) {
            project.setOutlineJson(toJson(body.get("outline")));
        }
        if (body.containsKey("layoutTheme")) {
            project.setLayoutTheme(text(body.get("layoutTheme"), MAX_LAYOUT_THEME));
        }
        if (body.containsKey("headingStyle")) {
            project.setHeadingStyle(text(body.get("headingStyle"), MAX_HEADING_STYLE));
        }
        if (body.containsKey("coverImages")) {
            project.setCoverImagesJson(toJson(body.get("coverImages")));
        }
        if (body.containsKey("coverPrompt")) {
            project.setCoverPrompt(text(body.get("coverPrompt")));
        }
        if (body.containsKey("llmModel")) {
            project.setLlmModel(text(body.get("llmModel"), MAX_LLM_MODEL));
        }
        if (body.containsKey("activeStep")) {
            project.setActiveStep(step(body.get("activeStep")));
        }
        if (body.containsKey("status")) {
            String status = text(body.get("status"));
            if (status != null && STATUSES.contains(status.toUpperCase(Locale.ROOT))) {
                project.setStatus(status.toUpperCase(Locale.ROOT));
            }
        }
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return JSONUtil.toJsonStr(value);
        } catch (Exception e) {
            return null;
        }
    }

    private Object parseJson(String json, boolean array) {
        if (json == null || json.isBlank()) {
            return array ? new ArrayList<>() : null;
        }
        try {
            return array ? JSONUtil.parseArray(json) : JSONUtil.parseObj(json);
        } catch (Exception e) {
            return array ? new ArrayList<>() : null;
        }
    }

    private String firstCover(String coverImagesJson) {
        if (coverImagesJson == null || coverImagesJson.isBlank()) {
            return null;
        }
        try {
            List<String> images = JSONUtil.toList(JSONUtil.parseArray(coverImagesJson), String.class);
            return images.isEmpty() ? null : images.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 把数据库异常翻译成可执行的提示，便于区分字段过长、表未迁移等不同问题。
     */
    private BusinessException saveError(Exception e) {
        String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
        if (message.contains("doesn't exist") || message.contains("unknown table")) {
            return new BusinessException(500, "文章数据表未初始化，请执行数据库迁移 V95");
        }
        if (message.contains("unknown column")) {
            return new BusinessException(500, "文章数据表结构不匹配，请检查 V95 迁移是否完整执行");
        }
        if (message.contains("data too long")) {
            return new BusinessException(500, "内容长度超出限制，请缩短主题、品牌或标题后重试");
        }
        return new BusinessException(500, "保存文章失败，请稍后重试");
    }

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    /**
     * 按数据库字段长度截断，避免长主题/长品牌触发 Data too long 导致保存接口 500。
     */
    private String text(Object value, int maxLength) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    private Integer integer(Object value) {
        try {
            return value == null ? null : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer step(Object value) {
        try {
            int step = value == null ? 0 : Integer.parseInt(String.valueOf(value));
            return Math.max(0, Math.min(MAX_STEP, step));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String fallbackTitle(String... candidates) {
        if (candidates != null) {
            for (String candidate : candidates) {
                if (candidate != null && !candidate.isBlank()) {
                    String trimmed = candidate.trim();
                    return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;
                }
            }
        }
        return "未命名文章";
    }
}
