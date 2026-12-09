package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.WorkflowAgentTemplate;
import com.marketing.generator.entity.WorkflowAgentTemplateVersion;
import com.marketing.generator.entity.WorkflowRun;
import com.marketing.generator.entity.WorkflowStepRun;
import com.marketing.generator.mapper.WorkflowAgentTemplateMapper;
import com.marketing.generator.mapper.WorkflowAgentTemplateVersionMapper;
import com.marketing.generator.mapper.WorkflowRunMapper;
import com.marketing.generator.mapper.WorkflowStepRunMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 管理端工作流模板治理：版本、发布、下线、回滚、灰度、熔断与运行监控。
 */
@Service
public class WorkflowAgentAdminService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{2,63}$");
    private static final int MAX_STEPS = 20;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final WorkflowAgentTemplateMapper templateMapper;
    private final WorkflowAgentTemplateVersionMapper versionMapper;
    private final WorkflowTemplateRegistry registry;
    private final WorkflowRunMapper runMapper;
    private final WorkflowStepRunMapper stepMapper;

    public WorkflowAgentAdminService(WorkflowAgentTemplateMapper templateMapper,
                                     WorkflowAgentTemplateVersionMapper versionMapper,
                                     WorkflowTemplateRegistry registry,
                                     WorkflowRunMapper runMapper,
                                     WorkflowStepRunMapper stepMapper) {
        this.templateMapper = templateMapper;
        this.versionMapper = versionMapper;
        this.registry = registry;
        this.runMapper = runMapper;
        this.stepMapper = stepMapper;
    }

    public List<WorkflowDtos.AdminTemplateVO> list() {
        List<WorkflowAgentTemplate> templates = templateMapper.selectList(
                new LambdaQueryWrapper<WorkflowAgentTemplate>().orderByDesc(WorkflowAgentTemplate::getId));
        List<WorkflowDtos.AdminTemplateVO> result = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (WorkflowAgentTemplate template : templates) {
            codes.add(template.getCode());
            result.add(toVO(template));
        }
        for (WorkflowDefinition definition : WorkflowTemplates.all()) {
            if (codes.contains(definition.getCode())) {
                continue;
            }
            WorkflowDtos.AdminTemplateVO vo = new WorkflowDtos.AdminTemplateVO();
            vo.setCode(definition.getCode());
            vo.setName(definition.getName());
            vo.setCategory(definition.getCategory());
            vo.setGoal(definition.getGoal());
            vo.setDescription(definition.getDescription());
            vo.setEstimatedSeconds(definition.getEstimatedSeconds());
            vo.setStatus("published");
            vo.setPublishedVersion(1);
            vo.setBuiltIn(true);
            vo.setEnabled(true);
            vo.setSortWeight(0);
            fillRunStats(vo);
            result.add(vo);
        }
        return result;
    }

    public WorkflowDtos.AdminTemplateDetailVO detail(String code) {
        WorkflowAgentTemplate template = findTemplate(code);
        WorkflowDtos.AdminTemplateDetailVO detail = new WorkflowDtos.AdminTemplateDetailVO();
        if (template == null) {
            WorkflowDefinition builtIn = builtIn(code);
            if (builtIn == null) {
                throw new BusinessException(404, "工作流模板不存在");
            }
            WorkflowDtos.AdminTemplateVO vo = new WorkflowDtos.AdminTemplateVO();
            vo.setCode(builtIn.getCode());
            vo.setName(builtIn.getName());
            vo.setCategory(builtIn.getCategory());
            vo.setGoal(builtIn.getGoal());
            vo.setDescription(builtIn.getDescription());
            vo.setEstimatedSeconds(builtIn.getEstimatedSeconds());
            vo.setStatus("published");
            vo.setPublishedVersion(1);
            vo.setBuiltIn(true);
            vo.setEnabled(true);
            fillRunStats(vo);
            detail.setTemplate(vo);
            detail.setDefinitionJson(JSONUtil.toJsonPrettyStr(builtIn));
            return detail;
        }
        detail.setTemplate(toVO(template));
        List<WorkflowAgentTemplateVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                        .eq(WorkflowAgentTemplateVersion::getTemplateId, template.getId())
                        .orderByDesc(WorkflowAgentTemplateVersion::getVersion));
        for (WorkflowAgentTemplateVersion version : versions) {
            WorkflowDtos.AdminVersionVO vo = new WorkflowDtos.AdminVersionVO();
            vo.setId(version.getId());
            vo.setVersion(version.getVersion());
            vo.setStatus(version.getStatus());
            vo.setRemark(version.getRemark());
            vo.setCreatedAt(version.getCreatedAt() == null ? null : version.getCreatedAt().format(TIME_FMT));
            vo.setDefinitionJson(version.getDefinitionJson());
            detail.getVersions().add(vo);
        }
        WorkflowAgentTemplateVersion current = currentVersion(template, versions);
        detail.setDefinitionJson(current == null ? null : current.getDefinitionJson());
        return detail;
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO create(WorkflowDtos.CreateTemplateRequest request) {
        String code = request.getCode() == null ? "" : request.getCode().trim();
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException(400, "模板编码需以小写字母开头，仅包含小写字母、数字与下划线，长度 3-64");
        }
        if (findTemplate(code) != null) {
            throw new BusinessException(400, "模板编码已存在");
        }
        String definitionJson = request.getDefinitionJson();
        WorkflowDefinition definition;
        if (StringUtils.hasText(definitionJson)) {
            definition = parseDefinition(definitionJson);
        } else if (StringUtils.hasText(request.getBaseCode())) {
            WorkflowDefinition base = builtIn(request.getBaseCode());
            if (base == null) {
                throw new BusinessException(404, "基础模板不存在");
            }
            definition = parseDefinition(JSONUtil.toJsonStr(base));
        } else {
            throw new BusinessException(400, "请提供模板定义或选择一个基础模板");
        }
        definition.setCode(code);
        if (StringUtils.hasText(request.getName())) {
            definition.setName(request.getName());
        }
        if (StringUtils.hasText(request.getCategory())) {
            definition.setCategory(request.getCategory());
        }
        if (StringUtils.hasText(request.getGoal())) {
            definition.setGoal(request.getGoal());
        }
        if (StringUtils.hasText(request.getDescription())) {
            definition.setDescription(request.getDescription());
        }
        if (request.getEstimatedSeconds() != null && request.getEstimatedSeconds() > 0) {
            definition.setEstimatedSeconds(request.getEstimatedSeconds());
        }

        WorkflowAgentTemplate template = new WorkflowAgentTemplate();
        template.setCode(code);
        template.setName(definition.getName() == null ? code : definition.getName());
        template.setCategory(defaultIfBlank(definition.getCategory(), "content"));
        template.setGoal(defaultIfBlank(definition.getGoal(), "grow"));
        template.setDescription(definition.getDescription());
        template.setEstimatedSeconds(definition.getEstimatedSeconds());
        template.setStatus("draft");
        template.setPublishedVersion(0);
        template.setSortWeight(0);
        template.setBuiltIn(builtIn(code) == null ? 0 : 1);
        template.setEnabled(1);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        templateMapper.insert(template);

        insertVersion(template, 1, definition, "draft", request.getRemark(), null);
        return detail(code);
    }

    /**
     * 保存草稿：已发布模板再次保存会生成新版本，已发布版本不可直接修改。
     */
    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO saveDraft(String code,
                                                        WorkflowDtos.SaveTemplateRequest request) {
        WorkflowAgentTemplate template = findTemplate(code);
        if (template == null) {
            WorkflowDefinition builtIn = builtIn(code);
            if (builtIn == null) {
                throw new BusinessException(404, "工作流模板不存在");
            }
            WorkflowDtos.CreateTemplateRequest create = new WorkflowDtos.CreateTemplateRequest();
            create.setCode(code);
            create.setBaseCode(code);
            create.setName(request.getName());
            create.setCategory(request.getCategory());
            create.setGoal(request.getGoal());
            create.setDescription(request.getDescription());
            create.setEstimatedSeconds(request.getEstimatedSeconds());
            create.setDefinitionJson(request.getDefinitionJson());
            create.setRemark(request.getRemark());
            create(create);
            template = findTemplate(code);
        }
        if (request.getName() != null) {
            template.setName(request.getName());
        }
        if (request.getCategory() != null) {
            template.setCategory(request.getCategory());
        }
        if (request.getGoal() != null) {
            template.setGoal(request.getGoal());
        }
        if (request.getDescription() != null) {
            template.setDescription(request.getDescription());
        }
        if (request.getEstimatedSeconds() != null) {
            template.setEstimatedSeconds(request.getEstimatedSeconds());
        }
        template.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(template);

        WorkflowDefinition definition = StringUtils.hasText(request.getDefinitionJson())
                ? parseDefinition(request.getDefinitionJson())
                : parseDefinition(currentDefinitionJson(template));
        definition.setCode(code);
        definition.setName(template.getName());
        definition.setCategory(template.getCategory());
        definition.setGoal(template.getGoal());
        definition.setDescription(template.getDescription());
        definition.setEstimatedSeconds(template.getEstimatedSeconds());

        WorkflowAgentTemplateVersion latest = latestVersion(template.getId());
        if (latest != null && "draft".equals(latest.getStatus())) {
            latest.setDefinitionJson(JSONUtil.toJsonStr(definition));
            latest.setRemark(request.getRemark());
            versionMapper.updateById(latest);
        } else {
            int next = latest == null ? 1 : latest.getVersion() + 1;
            insertVersion(template, next, definition, "draft", request.getRemark(), null);
        }
        return detail(code);
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO publish(String code, Integer version) {
        WorkflowAgentTemplate template = requireTemplate(code);
        WorkflowAgentTemplateVersion target;
        if (version == null) {
            target = latestVersion(template.getId());
        } else {
            target = versionMapper.selectOne(new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                    .eq(WorkflowAgentTemplateVersion::getTemplateId, template.getId())
                    .eq(WorkflowAgentTemplateVersion::getVersion, version)
                    .last("LIMIT 1"));
        }
        if (target == null) {
            throw new BusinessException(404, "模板版本不存在");
        }
        WorkflowDefinition definition = parseDefinition(target.getDefinitionJson());
        validateDefinition(definition, code);

        List<WorkflowAgentTemplateVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                        .eq(WorkflowAgentTemplateVersion::getTemplateId, template.getId()));
        for (WorkflowAgentTemplateVersion item : versions) {
            WorkflowAgentTemplateVersion update = new WorkflowAgentTemplateVersion();
            update.setId(item.getId());
            update.setStatus(item.getId().equals(target.getId()) ? "published" : "archived");
            versionMapper.updateById(update);
        }
        WorkflowAgentTemplate update = new WorkflowAgentTemplate();
        update.setId(template.getId());
        update.setStatus("published");
        update.setPublishedVersion(target.getVersion());
        update.setEnabled(1);
        update.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(update);
        registry.reload();
        return detail(code);
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO offline(String code) {
        WorkflowAgentTemplate template = requireTemplate(code);
        WorkflowAgentTemplate update = new WorkflowAgentTemplate();
        update.setId(template.getId());
        update.setStatus("offline");
        update.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(update);
        registry.reload();
        return detail(code);
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO rollback(String code, int version) {
        WorkflowAgentTemplate template = requireTemplate(code);
        WorkflowAgentTemplateVersion target = versionMapper.selectOne(
                new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                        .eq(WorkflowAgentTemplateVersion::getTemplateId, template.getId())
                        .eq(WorkflowAgentTemplateVersion::getVersion, version)
                        .last("LIMIT 1"));
        if (target == null) {
            throw new BusinessException(404, "模板版本不存在");
        }
        return publish(code, version);
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO updateGray(String code, WorkflowDtos.GrayRequest request) {
        WorkflowAgentTemplate template = requireTemplate(code);
        if (StringUtils.hasText(request.getGrayJson())) {
            try {
                JSONUtil.parseObj(request.getGrayJson());
            } catch (Exception e) {
                throw new BusinessException(400, "灰度规则必须是合法 JSON");
            }
        }
        WorkflowAgentTemplate update = new WorkflowAgentTemplate();
        update.setId(template.getId());
        update.setGrayJson(request.getGrayJson());
        if (request.getSortWeight() != null) {
            update.setSortWeight(request.getSortWeight());
        }
        update.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(update);
        registry.reload();
        return detail(code);
    }

    @Transactional
    public WorkflowDtos.AdminTemplateDetailVO toggleEnabled(String code, boolean enabled) {
        WorkflowAgentTemplate template = requireTemplate(code);
        WorkflowAgentTemplate update = new WorkflowAgentTemplate();
        update.setId(template.getId());
        update.setEnabled(enabled ? 1 : 0);
        update.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(update);
        registry.reload();
        return detail(code);
    }

    public WorkflowDtos.AdminStatsVO stats(String code) {
        WorkflowDtos.AdminStatsVO stats = new WorkflowDtos.AdminStatsVO();
        List<WorkflowRun> runs = runMapper.selectList(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getWorkflowCode, code)
                .orderByDesc(WorkflowRun::getId)
                .last("LIMIT 500"));
        if (runs.isEmpty()) {
            return stats;
        }
        long success = 0;
        long failed = 0;
        long running = 0;
        long points = 0;
        List<Long> durations = new ArrayList<>();
        List<Long> runIds = new ArrayList<>();
        for (WorkflowRun run : runs) {
            runIds.add(run.getId());
            if (run.getActualPoints() != null) {
                points += run.getActualPoints();
            }
            if ("success".equals(run.getStatus()) || "partial_success".equals(run.getStatus())) {
                success++;
            } else if ("failed".equals(run.getStatus())) {
                failed++;
            } else if (!"cancelled".equals(run.getStatus())) {
                running++;
            }
            if (run.getStartedAt() != null && run.getFinishedAt() != null) {
                durations.add(Duration.between(run.getStartedAt(), run.getFinishedAt()).toMillis());
            }
        }
        stats.setRunCount(runs.size());
        stats.setSuccessCount(success);
        stats.setFailedCount(failed);
        stats.setRunningCount(running);
        stats.setSuccessRate(runs.isEmpty() ? 0 : Math.round(success * 10000.0 / runs.size()) / 100.0);
        stats.setPointsConsumed(points);
        stats.setAvgDurationMs(average(durations));
        stats.setP95DurationMs(percentile(durations, 0.95));

        List<WorkflowStepRun> steps = stepMapper.selectList(new LambdaQueryWrapper<WorkflowStepRun>()
                .in(WorkflowStepRun::getRunId, runIds));
        Map<String, long[]> stepCounter = new LinkedHashMap<>();
        long failedSteps = 0;
        for (WorkflowStepRun step : steps) {
            long[] counter = stepCounter.computeIfAbsent(step.getStepKey(), key -> new long[2]);
            counter[0]++;
            if ("failed".equals(step.getStatus())) {
                counter[1]++;
                failedSteps++;
            }
        }
        stats.setStepFailureRate(steps.isEmpty() ? 0
                : Math.round(failedSteps * 10000.0 / steps.size()) / 100.0);
        for (Map.Entry<String, long[]> entry : stepCounter.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("stepKey", entry.getKey());
            item.put("total", entry.getValue()[0]);
            item.put("failed", entry.getValue()[1]);
            item.put("failureRate", entry.getValue()[0] == 0 ? 0
                    : Math.round(entry.getValue()[1] * 10000.0 / entry.getValue()[0]) / 100.0);
            stats.getStepStats().add(item);
        }
        return stats;
    }

    private WorkflowDtos.AdminTemplateVO toVO(WorkflowAgentTemplate template) {
        WorkflowDtos.AdminTemplateVO vo = new WorkflowDtos.AdminTemplateVO();
        vo.setId(template.getId());
        vo.setCode(template.getCode());
        vo.setName(template.getName());
        vo.setCategory(template.getCategory());
        vo.setGoal(template.getGoal());
        vo.setDescription(template.getDescription());
        vo.setEstimatedSeconds(template.getEstimatedSeconds());
        vo.setStatus(template.getStatus());
        vo.setPublishedVersion(template.getPublishedVersion());
        vo.setGrayJson(template.getGrayJson());
        vo.setSortWeight(template.getSortWeight());
        vo.setBuiltIn(Integer.valueOf(1).equals(template.getBuiltIn()));
        vo.setEnabled(Integer.valueOf(1).equals(template.getEnabled()));
        vo.setUpdatedAt(template.getUpdatedAt() == null ? null : template.getUpdatedAt().format(TIME_FMT));
        fillRunStats(vo);
        return vo;
    }

    private void fillRunStats(WorkflowDtos.AdminTemplateVO vo) {
        long total = count(runMapper.selectCount(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getWorkflowCode, vo.getCode())));
        long success = count(runMapper.selectCount(new LambdaQueryWrapper<WorkflowRun>()
                .eq(WorkflowRun::getWorkflowCode, vo.getCode())
                .in(WorkflowRun::getStatus, List.of("success", "partial_success"))));
        vo.setRunCount(total);
        vo.setSuccessCount(success);
        vo.setSuccessRate(total == 0 ? 0 : Math.round(success * 10000.0 / total) / 100.0);
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private long average(List<Long> values) {
        if (values.isEmpty()) {
            return 0;
        }
        long sum = 0;
        for (Long value : values) {
            sum += value;
        }
        return sum / values.size();
    }

    private long percentile(List<Long> values, double percentile) {
        if (values.isEmpty()) {
            return 0;
        }
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Comparator.naturalOrder());
        int index = (int) Math.ceil(sorted.size() * percentile) - 1;
        return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
    }

    private WorkflowAgentTemplate findTemplate(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        return templateMapper.selectOne(new LambdaQueryWrapper<WorkflowAgentTemplate>()
                .eq(WorkflowAgentTemplate::getCode, code)
                .last("LIMIT 1"));
    }

    private WorkflowAgentTemplate requireTemplate(String code) {
        WorkflowAgentTemplate template = findTemplate(code);
        if (template == null) {
            throw new BusinessException(404, "工作流模板不存在");
        }
        return template;
    }

    private WorkflowAgentTemplateVersion latestVersion(Long templateId) {
        return versionMapper.selectOne(new LambdaQueryWrapper<WorkflowAgentTemplateVersion>()
                .eq(WorkflowAgentTemplateVersion::getTemplateId, templateId)
                .orderByDesc(WorkflowAgentTemplateVersion::getVersion)
                .last("LIMIT 1"));
    }

    private WorkflowAgentTemplateVersion currentVersion(WorkflowAgentTemplate template,
                                                       List<WorkflowAgentTemplateVersion> versions) {
        if (versions.isEmpty()) {
            return null;
        }
        if (template.getPublishedVersion() != null && template.getPublishedVersion() > 0) {
            for (WorkflowAgentTemplateVersion version : versions) {
                if (template.getPublishedVersion().equals(version.getVersion())) {
                    return version;
                }
            }
        }
        return versions.get(0);
    }

    private String currentDefinitionJson(WorkflowAgentTemplate template) {
        WorkflowAgentTemplateVersion latest = latestVersion(template.getId());
        if (latest != null) {
            return latest.getDefinitionJson();
        }
        WorkflowDefinition builtIn = builtIn(template.getCode());
        if (builtIn == null) {
            throw new BusinessException(400, "模板缺少定义");
        }
        return JSONUtil.toJsonStr(builtIn);
    }

    private void insertVersion(WorkflowAgentTemplate template, int version, WorkflowDefinition definition,
                               String status, String remark, Long operatorId) {
        WorkflowAgentTemplateVersion entity = new WorkflowAgentTemplateVersion();
        entity.setTemplateId(template.getId());
        entity.setVersion(version);
        entity.setDefinitionJson(JSONUtil.toJsonStr(definition));
        entity.setStatus(status);
        entity.setRemark(remark);
        entity.setCreatedBy(operatorId);
        entity.setCreatedAt(LocalDateTime.now());
        versionMapper.insert(entity);
    }

    private WorkflowDefinition builtIn(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        for (WorkflowDefinition definition : WorkflowTemplates.all()) {
            if (definition.getCode().equals(code)) {
                return definition;
            }
        }
        return null;
    }

    private WorkflowDefinition parseDefinition(String json) {
        if (!StringUtils.hasText(json)) {
            throw new BusinessException(400, "模板定义为空");
        }
        try {
            WorkflowDefinition definition = JSONUtil.toBean(json, WorkflowDefinition.class);
            if (definition == null) {
                throw new BusinessException(400, "模板定义解析失败");
            }
            return definition;
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "模板定义解析失败：" + e.getMessage());
        }
    }

    private void validateDefinition(WorkflowDefinition definition, String code) {
        if (definition.getSteps() == null || definition.getSteps().isEmpty()) {
            throw new BusinessException(400, "模板至少需要一个步骤");
        }
        if (definition.getSteps().size() > MAX_STEPS) {
            throw new BusinessException(400, "模板步骤不能超过 " + MAX_STEPS + " 个");
        }
        Set<String> keys = new HashSet<>();
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            if (!StringUtils.hasText(step.getKey()) || !StringUtils.hasText(step.getType())) {
                throw new BusinessException(400, "步骤 key 与 type 不能为空");
            }
            if (!StringUtils.hasText(step.getName())) {
                throw new BusinessException(400, "步骤 " + step.getKey() + " 缺少名称");
            }
            if (!keys.add(step.getKey())) {
                throw new BusinessException(400, "步骤 key 重复：" + step.getKey());
            }
        }
        for (WorkflowDefinition.StepDef step : definition.getSteps()) {
            for (String dependency : step.getDependsOn()) {
                if (!keys.contains(dependency)) {
                    throw new BusinessException(400, "步骤 " + step.getKey() + " 依赖不存在：" + dependency);
                }
                if (dependency.equals(step.getKey())) {
                    throw new BusinessException(400, "步骤不能依赖自身：" + step.getKey());
                }
            }
        }
        if (definition.getInputSchema() == null) {
            definition.setInputSchema(new ArrayList<>());
        }
        definition.setCode(code);
    }

    private String defaultIfBlank(String value, String fallback) {
        return StringUtils.hasText(value) ? value : fallback;
    }
}
