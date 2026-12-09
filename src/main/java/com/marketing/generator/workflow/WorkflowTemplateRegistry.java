package com.marketing.generator.workflow;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.WorkflowAgentTemplate;
import com.marketing.generator.entity.WorkflowAgentTemplateVersion;
import com.marketing.generator.mapper.WorkflowAgentTemplateMapper;
import com.marketing.generator.mapper.WorkflowAgentTemplateVersionMapper;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流模板注册表：内置模板打底，数据库已发布版本按 code 覆盖。
 * 运行实例会保存定义快照，因此下线或回滚不影响已创建的运行。
 */
@Slf4j
@Component
public class WorkflowTemplateRegistry {

    private final Map<String, ManagedTemplate> definitions = new LinkedHashMap<>();

    @Autowired(required = false)
    private WorkflowAgentTemplateMapper templateMapper;

    @Autowired(required = false)
    private WorkflowAgentTemplateVersionMapper versionMapper;

    public WorkflowTemplateRegistry() {
        registerBuiltIns();
    }

    @PostConstruct
    public void init() {
        reload();
    }

    /**
     * 重新加载数据库已发布模板；数据库不可用时保留内置模板。
     */
    public synchronized void reload() {
        Map<String, ManagedTemplate> loaded = new LinkedHashMap<>();
        for (WorkflowDefinition definition : WorkflowTemplates.all()) {
            loaded.put(definition.getCode(), ManagedTemplate.builtIn(definition));
        }
        if (templateMapper == null || versionMapper == null) {
            definitions.clear();
            definitions.putAll(loaded);
            return;
        }
        try {
            List<WorkflowAgentTemplate> templates = templateMapper.selectList(null);
            for (WorkflowAgentTemplate template : templates) {
                String code = template.getCode();
                if (!StringUtils.hasText(code)) {
                    continue;
                }
                if ("offline".equals(template.getStatus())
                        || !Integer.valueOf(1).equals(template.getEnabled())
                        || template.getPublishedVersion() == null
                        || template.getPublishedVersion() <= 0) {
                    ManagedTemplate placeholder = loaded.get(code);
                    WorkflowDefinition baseDefinition = placeholder == null
                            ? null : placeholder.getDefinition();
                    if (baseDefinition == null) {
                        baseDefinition = new WorkflowDefinition();
                        baseDefinition.setCode(code);
                        baseDefinition.setName(template.getName());
                    }
                    ManagedTemplate paused = ManagedTemplate.database(template, baseDefinition);
                    paused.setEnabled(false);
                    if (template.getPublishedVersion() == null || template.getPublishedVersion() <= 0) {
                        paused.setStatus("draft");
                        loaded.remove(code);
                    } else {
                        paused.setStatus(template.getStatus());
                        loaded.put(code, paused);
                    }
                    continue;
                }
                WorkflowAgentTemplateVersion version = versionMapper.selectOne(
                        new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                                .eq(WorkflowAgentTemplateVersion::getTemplateId, template.getId())
                                .eq(WorkflowAgentTemplateVersion::getVersion, template.getPublishedVersion())
                                .last("LIMIT 1"));
                if (version == null || !StringUtils.hasText(version.getDefinitionJson())) {
                    continue;
                }
                WorkflowDefinition definition = parse(version.getDefinitionJson());
                if (definition == null) {
                    log.warn("[工作流] 模板 {} v{} 定义解析失败，保留内置模板", code, template.getPublishedVersion());
                    continue;
                }
                if (!StringUtils.hasText(definition.getCode())) {
                    definition.setCode(code);
                }
                ManagedTemplate managed = ManagedTemplate.database(template, definition);
                loaded.put(code, managed);
            }
        } catch (Exception e) {
            log.warn("[工作流] 加载数据库模板失败，继续使用内置模板: {}", e.getMessage());
        }
        definitions.clear();
        definitions.putAll(loaded);
    }

    public List<WorkflowDefinition> list() {
        List<ManagedTemplate> active = activeTemplates();
        List<WorkflowDefinition> result = new ArrayList<>();
        for (ManagedTemplate item : active) {
            result.add(item.getDefinition());
        }
        return result;
    }

    public List<ManagedTemplate> activeTemplates() {
        List<ManagedTemplate> result = new ArrayList<>();
        for (ManagedTemplate item : definitions.values()) {
            if (item.isEnabled() && "published".equals(item.getStatus())) {
                result.add(item);
            }
        }
        result.sort(Comparator.comparingInt(ManagedTemplate::getSortWeight).reversed());
        return result;
    }

    public WorkflowDefinition get(String code) {
        ManagedTemplate managed = code == null ? null : definitions.get(code);
        if (managed == null || !managed.isEnabled() || !"published".equals(managed.getStatus())) {
            return null;
        }
        return managed.getDefinition();
    }

    public ManagedTemplate meta(String code) {
        return code == null ? null : definitions.get(code);
    }

    /**
     * 返回模板状态：published / offline / draft / null（不存在）。
     */
    public String status(String code) {
        ManagedTemplate managed = meta(code);
        return managed == null ? null : managed.getStatus();
    }

    /**
     * 灰度判断：灰度条件同时配置时需全部命中；未配置灰度则所有用户可见。
     */
    public boolean visibleTo(String code, Long userId, String memberLevel, String channel) {
        ManagedTemplate managed = meta(code);
        if (managed == null || !managed.isEnabled() || !"published".equals(managed.getStatus())) {
            return false;
        }
        if (!StringUtils.hasText(managed.getGrayJson())) {
            return true;
        }
        try {
            JSONObject gray = JSONUtil.parseObj(managed.getGrayJson());
            List<String> tails = gray.getBeanList("userTail", String.class);
            if (tails != null && !tails.isEmpty()) {
                String tail = userId == null ? "" : String.valueOf(userId % 10);
                if (!tails.contains(tail)) {
                    return false;
                }
            }
            List<String> levels = gray.getBeanList("memberLevels", String.class);
            if (levels != null && !levels.isEmpty()
                    && (memberLevel == null || !levels.contains(memberLevel))) {
                return false;
            }
            List<String> channels = gray.getBeanList("channels", String.class);
            if (channels != null && !channels.isEmpty()
                    && (channel == null || !channels.contains(channel))) {
                return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("[工作流] 模板 {} 灰度配置解析失败，按全量可见处理: {}", code, e.getMessage());
            return true;
        }
    }

    public void register(WorkflowDefinition definition) {
        if (definition == null || !StringUtils.hasText(definition.getCode())) {
            return;
        }
        definitions.put(definition.getCode(), ManagedTemplate.builtIn(definition));
    }

    private WorkflowDefinition parse(String json) {
        try {
            return JSONUtil.toBean(json, WorkflowDefinition.class);
        } catch (Exception e) {
            return null;
        }
    }

    private void registerBuiltIns() {
        for (WorkflowDefinition definition : WorkflowTemplates.all()) {
            definitions.put(definition.getCode(), ManagedTemplate.builtIn(definition));
        }
    }

    /**
     * 模板运行时元信息。
     */
    @Data
    public static class ManagedTemplate {
        private WorkflowDefinition definition;
        private String status = "published";
        private boolean enabled = true;
        private String grayJson;
        private int sortWeight;
        private boolean builtIn;
        private int version = 1;
        private Long templateId;

        static ManagedTemplate builtIn(WorkflowDefinition definition) {
            ManagedTemplate item = new ManagedTemplate();
            item.setDefinition(definition);
            item.setBuiltIn(true);
            item.setStatus("published");
            item.setEnabled(true);
            return item;
        }

        static ManagedTemplate database(WorkflowAgentTemplate template, WorkflowDefinition definition) {
            if (StringUtils.hasText(template.getName())) {
                definition.setName(template.getName());
            }
            if (StringUtils.hasText(template.getCategory())) {
                definition.setCategory(template.getCategory());
            }
            if (StringUtils.hasText(template.getGoal())) {
                definition.setGoal(template.getGoal());
            }
            if (StringUtils.hasText(template.getDescription())) {
                definition.setDescription(template.getDescription());
            }
            if (template.getEstimatedSeconds() != null) {
                definition.setEstimatedSeconds(template.getEstimatedSeconds());
            }
            ManagedTemplate item = new ManagedTemplate();
            item.setDefinition(definition);
            item.setTemplateId(template.getId());
            item.setStatus(template.getStatus());
            item.setEnabled(Integer.valueOf(1).equals(template.getEnabled()));
            item.setGrayJson(template.getGrayJson());
            item.setSortWeight(template.getSortWeight() == null ? 0 : template.getSortWeight());
            item.setBuiltIn(false);
            item.setVersion(template.getPublishedVersion() == null ? 0 : template.getPublishedVersion());
            return item;
        }
    }
}
