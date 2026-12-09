package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.XhsNoteProject;
import com.marketing.generator.mapper.XhsNoteProjectMapper;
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
 * 小红书笔记项目：保存工作台每一步的输入与生成结果，支持随时打开继续编辑。
 */
@Service
public class XhsNoteProjectService {

    private static final int MAX_LIST_SIZE = 50;
    private static final Set<String> STATUSES = Set.of("DRAFT", "COMPLETED");

    private final XhsNoteProjectMapper projectMapper;

    public XhsNoteProjectService(XhsNoteProjectMapper projectMapper) {
        this.projectMapper = projectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> create(Long userId, Map<String, Object> body) {
        XhsNoteProject project = new XhsNoteProject();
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
        projectMapper.insert(project);
        return detail(userId, project.getId());
    }

    public List<Map<String, Object>> list(Long userId) {
        List<XhsNoteProject> projects = projectMapper.selectList(new LambdaQueryWrapper<XhsNoteProject>()
                .eq(XhsNoteProject::getUserId, userId)
                .orderByDesc(XhsNoteProject::getUpdateTime)
                .orderByDesc(XhsNoteProject::getId)
                .last("LIMIT " + MAX_LIST_SIZE));
        List<Map<String, Object>> result = new ArrayList<>();
        for (XhsNoteProject project : projects) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", project.getId());
            item.put("title", fallbackTitle(project.getTitle(), project.getTopic()));
            item.put("brand", project.getBrand());
            item.put("topic", project.getTopic());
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
        XhsNoteProject project = requireOwned(projectId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", project.getId());
        result.put("title", project.getTitle());
        result.put("brand", project.getBrand());
        result.put("topic", project.getTopic());
        result.put("targetUser", project.getTargetUser());
        result.put("scene", project.getScene());
        result.put("keyword", project.getKeyword());
        result.put("body", project.getBody());
        result.put("tagsText", project.getTagsText());
        result.put("llmModel", project.getLlmModel());
        result.put("activeStep", project.getActiveStep() == null ? 0 : project.getActiveStep());
        result.put("status", project.getStatus() == null ? "DRAFT" : project.getStatus());
        result.put("topicPlan", parseJson(project.getTopicPlanJson(), false));
        result.put("coverPlan", parseJson(project.getCoverPlanJson(), false));
        result.put("pinned", parseJson(project.getPinnedJson(), false));
        result.put("coverImages", parseJson(project.getCoverImagesJson(), true));
        result.put("coverStyle", project.getCoverStyle());
        result.put("coverAspect", project.getCoverAspect());
        result.put("imageModel", project.getImageModel());
        result.put("createTime", project.getCreateTime());
        result.put("updateTime", project.getUpdateTime());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> update(Long userId, Long projectId, Map<String, Object> body) {
        XhsNoteProject origin = requireOwned(projectId, userId);
        XhsNoteProject update = new XhsNoteProject();
        update.setId(projectId);
        applyBody(update, body);
        if (update.getTitle() == null && origin.getTitle() == null) {
            update.setTitle("");
        }
        update.setUpdateTime(LocalDateTime.now());
        projectMapper.updateById(update);
        return detail(userId, projectId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long userId, Long projectId) {
        requireOwned(projectId, userId);
        projectMapper.deleteById(projectId);
    }

    private XhsNoteProject requireOwned(Long projectId, Long userId) {
        if (projectId == null) {
            throw new BusinessException(400, "项目ID不能为空");
        }
        XhsNoteProject project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(404, "项目不存在");
        }
        if (!project.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权访问该项目");
        }
        return project;
    }

    private void applyBody(XhsNoteProject project, Map<String, Object> body) {
        if (body == null) {
            return;
        }
        if (body.containsKey("title")) {
            project.setTitle(text(body.get("title")));
        }
        if (body.containsKey("brand")) {
            project.setBrand(text(body.get("brand")));
        }
        if (body.containsKey("topic")) {
            project.setTopic(text(body.get("topic")));
        }
        if (body.containsKey("targetUser")) {
            project.setTargetUser(text(body.get("targetUser")));
        }
        if (body.containsKey("scene")) {
            project.setScene(text(body.get("scene")));
        }
        if (body.containsKey("keyword")) {
            project.setKeyword(text(body.get("keyword")));
        }
        if (body.containsKey("body")) {
            project.setBody(text(body.get("body")));
        }
        if (body.containsKey("tagsText")) {
            project.setTagsText(text(body.get("tagsText")));
        }
        if (body.containsKey("llmModel")) {
            project.setLlmModel(text(body.get("llmModel")));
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
        if (body.containsKey("topicPlan")) {
            project.setTopicPlanJson(toJson(body.get("topicPlan")));
        }
        if (body.containsKey("coverPlan")) {
            project.setCoverPlanJson(toJson(body.get("coverPlan")));
        }
        if (body.containsKey("pinned")) {
            project.setPinnedJson(toJson(body.get("pinned")));
        }
        if (body.containsKey("coverImages")) {
            project.setCoverImagesJson(toJson(body.get("coverImages")));
        }
        if (body.containsKey("coverStyle")) {
            project.setCoverStyle(text(body.get("coverStyle")));
        }
        if (body.containsKey("coverAspect")) {
            project.setCoverAspect(text(body.get("coverAspect")));
        }
        if (body.containsKey("imageModel")) {
            project.setImageModel(text(body.get("imageModel")));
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

    private String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Integer step(Object value) {
        try {
            int step = value == null ? 0 : Integer.parseInt(String.valueOf(value));
            return Math.max(0, Math.min(4, step));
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
        return "未命名笔记";
    }
}
