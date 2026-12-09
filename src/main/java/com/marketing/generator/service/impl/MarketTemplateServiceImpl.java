package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.MarketTemplateCreateDTO;
import com.marketing.generator.dto.MarketTemplatePageQuery;
import com.marketing.generator.dto.MarketTemplateVO;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.engine.TemplateVariableSchemaValidator;
import com.marketing.generator.entity.MarketCategory;
import com.marketing.generator.entity.MarketTemplate;
import com.marketing.generator.entity.MarketTemplateAudit;
import com.marketing.generator.entity.MarketTemplateRating;
import com.marketing.generator.entity.MarketTemplateVersion;
import com.marketing.generator.mapper.MarketCategoryMapper;
import com.marketing.generator.mapper.MarketTemplateAuditMapper;
import com.marketing.generator.mapper.MarketTemplateMapper;
import com.marketing.generator.mapper.MarketTemplateRatingMapper;
import com.marketing.generator.mapper.MarketTemplateVersionMapper;
import com.marketing.generator.service.MarketTemplateService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 应用市场模板服务实现：
 *  - 用户浏览（分类筛选 + 关键词搜索 + 排序：popular/rating/latest）
 *  - 详情、使用次数自增、评分
 *  - 管理端 CRUD、审核上下架、推荐设置、统计
 */
@Slf4j
@Service
public class MarketTemplateServiceImpl implements MarketTemplateService {

    private final MarketTemplateMapper marketTemplateMapper;
    private final MarketCategoryMapper marketCategoryMapper;
    private final MarketTemplateRatingMapper ratingMapper;
    private final MarketTemplateAuditMapper auditMapper;
    private final MarketTemplateVersionMapper versionMapper;

    public MarketTemplateServiceImpl(MarketTemplateMapper marketTemplateMapper,
                                     MarketCategoryMapper marketCategoryMapper,
                                     MarketTemplateRatingMapper ratingMapper,
                                     MarketTemplateAuditMapper auditMapper,
                                     MarketTemplateVersionMapper versionMapper) {
        this.marketTemplateMapper = marketTemplateMapper;
        this.marketCategoryMapper = marketCategoryMapper;
        this.ratingMapper = ratingMapper;
        this.auditMapper = auditMapper;
        this.versionMapper = versionMapper;
    }

    @Override
    public Page<MarketTemplateVO> browse(MarketTemplatePageQuery query) {
        long page = query.getPage() == null ? 1L : query.getPage();
        long size = query.getSize() == null ? 12L : query.getSize();
        Page<MarketTemplate> modelPage = new Page<>(page, size);
        LambdaQueryWrapper<MarketTemplate> wrapper = new LambdaQueryWrapper<MarketTemplate>()
                // 用户端只展示已发布模板
                .eq(MarketTemplate::getStatus, "published");
        if (StringUtils.hasText(query.getCategory())) {
            wrapper.eq(MarketTemplate::getCategory, query.getCategory());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(MarketTemplate::getName, kw)
                    .or().like(MarketTemplate::getDescription, kw)
                    .or().like(MarketTemplate::getTags, kw));
        }
        // 排序：popular(使用次数)/rating(评分)/latest(创建时间)
        String sort = query.getSort() == null ? "popular" : query.getSort().toLowerCase();
        switch (sort) {
            case "rating":
                wrapper.orderByDesc(MarketTemplate::getRating)
                        .orderByDesc(MarketTemplate::getUseCount);
                break;
            case "latest":
                wrapper.orderByDesc(MarketTemplate::getCreateTime)
                        .orderByDesc(MarketTemplate::getId);
                break;
            case "popular":
            default:
                wrapper.orderByDesc(MarketTemplate::getUseCount)
                        .orderByDesc(MarketTemplate::getRating);
                break;
        }
        marketTemplateMapper.selectPage(modelPage, wrapper);
        Page<MarketTemplateVO> result = new Page<>(modelPage.getCurrent(), modelPage.getSize(), modelPage.getTotal());
        result.setRecords(modelPage.getRecords().stream()
                .map(MarketTemplateVO::from)
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public MarketTemplateVO detail(Long id) {
        return MarketTemplateVO.from(requireTemplate(id));
    }

    @Override
    public String useTemplate(Long id) {
        MarketTemplate template = requireTemplate(id);
        if (!"published".equals(template.getStatus())) {
            throw new BusinessException(400, "该模板未发布，无法使用");
        }
        // 原子自增使用次数
        marketTemplateMapper.update(null, new LambdaUpdateWrapper<MarketTemplate>()
                .eq(MarketTemplate::getId, id)
                .setSql("use_count = use_count + 1"));
        log.info("用户使用模板 id={}, name={}", id, template.getName());
        return template.getTemplateConfig();
    }

    @Override
    public void rate(Long id, Long userId, double rating) {
        requireTemplate(id);
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (rating < 0 || rating > 5) {
            throw new BusinessException(400, "评分范围 0-5");
        }
        BigDecimal r = BigDecimal.valueOf(rating).setScale(2, RoundingMode.HALF_UP);
        // A6 防刷：同一用户对同一模板只有一条评分，重复打分覆盖而非累加人数
        MarketTemplateRating exist = ratingMapper.selectOne(
                new LambdaQueryWrapper<MarketTemplateRating>()
                        .eq(MarketTemplateRating::getTemplateId, id)
                        .eq(MarketTemplateRating::getUserId, userId));
        if (exist == null) {
            MarketTemplateRating row = new MarketTemplateRating();
            row.setTemplateId(id);
            row.setUserId(userId);
            row.setRating(r);
            ratingMapper.insert(row);
        } else {
            exist.setRating(r);
            ratingMapper.updateById(exist);
        }
        // 重新聚合计分与人数，避免被刷量虚增
        List<MarketTemplateRating> all = ratingMapper.selectList(
                new LambdaQueryWrapper<MarketTemplateRating>().eq(MarketTemplateRating::getTemplateId, id));
        int count = all == null ? 0 : all.size();
        BigDecimal avg = BigDecimal.ZERO;
        if (count > 0) {
            BigDecimal sum = all.stream()
                    .map(x -> x.getRating() == null ? BigDecimal.ZERO : x.getRating())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            avg = sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        }
        marketTemplateMapper.update(null, new LambdaUpdateWrapper<MarketTemplate>()
                .eq(MarketTemplate::getId, id)
                .set(MarketTemplate::getRating, avg)
                .set(MarketTemplate::getRatingCount, count));
        log.info("模板评分 id={}, userId={}, rating={}, avg={}, count={}", id, userId, rating, avg, count);
    }

    @Override
    public List<MarketTemplateVO> recommended() {
        List<MarketTemplate> list = marketTemplateMapper.selectList(
                new LambdaQueryWrapper<MarketTemplate>()
                        .eq(MarketTemplate::getStatus, "published")
                        .eq(MarketTemplate::getIsRecommended, 1)
                        .orderByDesc(MarketTemplate::getRating)
                        .orderByDesc(MarketTemplate::getUseCount)
                        .last("LIMIT 6"));
        return list.stream().map(MarketTemplateVO::from).collect(Collectors.toList());
    }

    @Override
    public List<MarketCategory> categories() {
        return marketCategoryMapper.selectList(
                new LambdaQueryWrapper<MarketCategory>()
                        .eq(MarketCategory::getEnabled, 1)
                        .orderByAsc(MarketCategory::getSortOrder));
    }

    @Override
    public List<TemplateEffectVO> effectRanking(int limit) {
        int size = limit <= 0 ? 10 : Math.min(limit, 50);
        return marketTemplateMapper.selectEffectRanking(size);
    }

    @Override
    public TemplateEffectVO effectOf(Long templateId) {
        requireTemplate(templateId);
        return marketTemplateMapper.selectEffectOf(templateId);
    }

    // ---------------- 管理端 ----------------

    @Override
    public List<MarketTemplate> listAll(String category, String status, String keyword) {
        LambdaQueryWrapper<MarketTemplate> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(category)) {
            wrapper.eq(MarketTemplate::getCategory, category);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(MarketTemplate::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(MarketTemplate::getName, kw)
                    .or().like(MarketTemplate::getTags, kw));
        }
        wrapper.orderByDesc(MarketTemplate::getId);
        return marketTemplateMapper.selectList(wrapper);
    }

    @Override
    public Long create(MarketTemplateCreateDTO dto) {
        TemplateVariableSchemaValidator.validate(dto.getTemplateConfig(), dto.getVariableSchema());
        MarketTemplate template = new MarketTemplate();
        template.setName(dto.getName());
        template.setDescription(dto.getDescription());
        template.setCategory(dto.getCategory() == null ? "其他" : dto.getCategory());
        template.setIcon(dto.getIcon());
        template.setTemplateConfig(dto.getTemplateConfig());
        template.setVariableSchema(dto.getVariableSchema());
        template.setAuthor(dto.getAuthor());
        template.setCreatorId(SecurityUtil.currentUserId());
        template.setVersion(1);
        // 新建统一进入待审核，状态只能通过审核接口变更，避免直接上架绕过审核
        template.setStatus("pending");
        template.setIsRecommended(dto.getIsRecommended() == null ? 0 : dto.getIsRecommended());
        template.setUseCount(0);
        template.setRating(BigDecimal.ZERO);
        template.setRatingCount(0);
        template.setTags(dto.getTags());
        marketTemplateMapper.insert(template);
        saveVersionSnapshot(template.getId(), 1, template.getTemplateConfig(),
                template.getVariableSchema(), template.getCreatorId());
        log.info("创建模板 id={}, name={}", template.getId(), template.getName());
        return template.getId();
    }

    @Override
    public void update(Long id, MarketTemplateCreateDTO dto) {
        MarketTemplate template = requireTemplate(id);
        if (StringUtils.hasText(dto.getName())) {
            template.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            template.setDescription(dto.getDescription());
        }
        if (StringUtils.hasText(dto.getCategory())) {
            template.setCategory(dto.getCategory());
        }
        if (dto.getIcon() != null) {
            template.setIcon(dto.getIcon());
        }
        if (dto.getTemplateConfig() != null) {
            template.setTemplateConfig(dto.getTemplateConfig());
        }
        if (dto.getVariableSchema() != null) {
            template.setVariableSchema(dto.getVariableSchema());
        }
        if (dto.getAuthor() != null) {
            template.setAuthor(dto.getAuthor());
        }
        // 编辑不修改状态：上架/驳回必须走审核接口，避免通过编辑绕过审核
        if (dto.getIsRecommended() != null) {
            template.setIsRecommended(dto.getIsRecommended());
        }
        if (dto.getTags() != null) {
            template.setTags(dto.getTags());
        }
        TemplateVariableSchemaValidator.validate(template.getTemplateConfig(), template.getVariableSchema());
        int currentVersion = template.getVersion() == null ? 1 : template.getVersion();
        int newVersion = currentVersion + 1;
        template.setVersion(newVersion);
        marketTemplateMapper.updateById(template);
        saveVersionSnapshot(id, newVersion, template.getTemplateConfig(),
                template.getVariableSchema(), SecurityUtil.currentUserId());
    }

    @Override
    public void delete(Long id) {
        requireTemplate(id);
        marketTemplateMapper.deleteById(id);
        log.info("删除模板 id={}", id);
    }

    @Override
    public void updateStatus(Long id, String status) {
        if (!"published".equals(status) && !"rejected".equals(status)
                && !"pending".equals(status) && !"draft".equals(status)) {
            throw new BusinessException(400, "非法状态: " + status);
        }
        MarketTemplate template = requireTemplate(id);
        template.setStatus(status);
        marketTemplateMapper.updateById(template);
        log.info("模板审核 id={}, status={}", id, status);
    }

    @Override
    public void toggleRecommend(Long id) {
        MarketTemplate template = requireTemplate(id);
        int current = template.getIsRecommended() == null ? 0 : template.getIsRecommended();
        template.setIsRecommended(current == 1 ? 0 : 1);
        marketTemplateMapper.updateById(template);
    }

    @Override
    public Map<String, Object> stats() {
        Map<String, Object> stats = new HashMap<>();
        // 总数
        Long total = marketTemplateMapper.selectCount(null);
        stats.put("total", total == null ? 0 : total);

        // 已发布数
        Long published = marketTemplateMapper.selectCount(
                new LambdaQueryWrapper<MarketTemplate>().eq(MarketTemplate::getStatus, "published"));
        stats.put("published", published == null ? 0 : published);

        // 待审核数
        Long pending = marketTemplateMapper.selectCount(
                new LambdaQueryWrapper<MarketTemplate>().eq(MarketTemplate::getStatus, "pending"));
        stats.put("pending", pending == null ? 0 : pending);

        // 推荐数
        Long recommended = marketTemplateMapper.selectCount(
                new LambdaQueryWrapper<MarketTemplate>().eq(MarketTemplate::getIsRecommended, 1));
        stats.put("recommended", recommended == null ? 0 : recommended);

        // 各分类数
        List<Map<String, Object>> categoryStats = new ArrayList<>();
        List<MarketTemplate> all = marketTemplateMapper.selectList(null);
        Map<String, Long> categoryCount = all.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getCategory() == null ? "其他" : t.getCategory(),
                        Collectors.counting()));
        for (Map.Entry<String, Long> e : categoryCount.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("category", e.getKey());
            item.put("count", e.getValue());
            categoryStats.add(item);
        }
        stats.put("categoryStats", categoryStats);

        // 各状态数
        Map<String, Long> statusCount = all.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getStatus() == null ? "draft" : t.getStatus(),
                        Collectors.counting()));
        List<Map<String, Object>> statusStats = new ArrayList<>();
        for (Map.Entry<String, Long> e : statusCount.entrySet()) {
            Map<String, Object> item = new HashMap<>();
            item.put("status", e.getKey());
            item.put("count", e.getValue());
            statusStats.add(item);
        }
        stats.put("statusStats", statusStats);

        return stats;
    }

    // -------- A6: 创作者提交 / 审核 / 版本 --------

    @Override
    public Long submit(MarketTemplateCreateDTO dto, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        TemplateVariableSchemaValidator.validate(dto.getTemplateConfig(), dto.getVariableSchema());
        MarketTemplate template = new MarketTemplate();
        template.setName(dto.getName());
        template.setDescription(dto.getDescription());
        template.setCategory(dto.getCategory() == null ? "其他" : dto.getCategory());
        template.setIcon(dto.getIcon());
        template.setTemplateConfig(dto.getTemplateConfig());
        template.setVariableSchema(dto.getVariableSchema());
        template.setAuthor(dto.getAuthor());
        template.setCreatorId(userId);
        template.setVersion(1);
        template.setStatus("pending");
        template.setIsRecommended(0);
        template.setUseCount(0);
        template.setRating(BigDecimal.ZERO);
        template.setRatingCount(0);
        template.setTags(dto.getTags());
        marketTemplateMapper.insert(template);
        saveVersionSnapshot(template.getId(), 1, template.getTemplateConfig(),
                template.getVariableSchema(), userId);
        log.info("创作者提交模板 id={}, name={}, userId={}", template.getId(), template.getName(), userId);
        return template.getId();
    }

    @Override
    public void audit(Long id, String decision, String note, Long operatorId) {
        if (!"published".equals(decision) && !"rejected".equals(decision)) {
            throw new BusinessException(400, "非法审核决定: " + decision);
        }
        updateStatus(id, decision);
        recordAudit(id, decision, note, operatorId);
        log.info("模板审核 id={}, decision={}", id, decision);
    }

    @Override
    public List<MarketTemplateVersion> listVersions(Long id) {
        requireTemplate(id);
        return versionMapper.selectList(
                new LambdaQueryWrapper<MarketTemplateVersion>()
                        .eq(MarketTemplateVersion::getTemplateId, id)
                        .orderByDesc(MarketTemplateVersion::getVersion));
    }

    @Override
    public void rollback(Long id, Integer targetVersion, Long operatorId) {
        if (targetVersion == null) {
            throw new BusinessException(400, "targetVersion 不能为空");
        }
        MarketTemplate template = requireTemplate(id);
        MarketTemplateVersion target = versionMapper.selectOne(
                new LambdaQueryWrapper<MarketTemplateVersion>()
                        .eq(MarketTemplateVersion::getTemplateId, id)
                        .eq(MarketTemplateVersion::getVersion, targetVersion));
        if (target == null) {
            throw new BusinessException(404, "目标版本不存在: " + targetVersion);
        }
        template.setTemplateConfig(target.getTemplateConfig());
        template.setVariableSchema(target.getVariableSchema());
        int current = template.getVersion() == null ? 1 : template.getVersion();
        int newVersion = current + 1;
        template.setVersion(newVersion);
        marketTemplateMapper.updateById(template);
        saveVersionSnapshot(id, newVersion, target.getTemplateConfig(),
                target.getVariableSchema(), operatorId);
        recordAudit(id, "rollback", "回滚到版本 " + targetVersion, operatorId);
        log.info("模板回滚 id={}, targetVersion={}, newVersion={}", id, targetVersion, newVersion);
    }

    private void saveVersionSnapshot(Long templateId, Integer version, String config,
                                     String schema, Long updatedBy) {
        MarketTemplateVersion v = new MarketTemplateVersion();
        v.setTemplateId(templateId);
        v.setVersion(version);
        v.setTemplateConfig(config);
        v.setVariableSchema(schema);
        v.setUpdatedBy(updatedBy);
        versionMapper.insert(v);
    }

    private void recordAudit(Long templateId, String action, String note, Long operatorId) {
        MarketTemplateAudit a = new MarketTemplateAudit();
        a.setTemplateId(templateId);
        a.setAction(action);
        a.setNote(note);
        a.setOperatorId(operatorId);
        auditMapper.insert(a);
    }

    private MarketTemplate requireTemplate(Long id) {
        MarketTemplate template = marketTemplateMapper.selectById(id);
        if (template == null) {
            throw new BusinessException(404, "模板不存在");
        }
        return template;
    }
}
