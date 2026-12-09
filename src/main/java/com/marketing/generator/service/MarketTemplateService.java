package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.MarketTemplateCreateDTO;
import com.marketing.generator.dto.MarketTemplatePageQuery;
import com.marketing.generator.dto.MarketTemplateVO;
import com.marketing.generator.dto.TemplateEffectVO;
import com.marketing.generator.entity.MarketCategory;
import com.marketing.generator.entity.MarketTemplate;
import com.marketing.generator.entity.MarketTemplateVersion;

import java.util.List;
import java.util.Map;

public interface MarketTemplateService {

    /** 用户浏览模板(分类筛选+关键词搜索+排序) */
    Page<MarketTemplateVO> browse(MarketTemplatePageQuery query);

    /** 模板详情 */
    MarketTemplateVO detail(Long id);

    /** 使用模板(自增 use_count，返回预填参数) */
    String useTemplate(Long id);

    /** 模板评分（A6 防刷：同一用户重复评分覆盖，不重复累计人数） */
    void rate(Long id, Long userId, double rating);

    /** 创作者提交模板（状态置为 pending 待审核） */
    Long submit(MarketTemplateCreateDTO dto, Long userId);

    /** 审核模板（decision: published/rejected），写入审核记录 */
    void audit(Long id, String decision, String note, Long operatorId);

    /** 模板版本历史快照列表（用于差异展示与回滚） */
    List<MarketTemplateVersion> listVersions(Long id);

    /** 回滚到指定版本，写入审核记录 */
    void rollback(Long id, Integer targetVersion, Long operatorId);

    /** 推荐模板列表 */
    List<MarketTemplateVO> recommended();

    /** 分类列表 */
    List<MarketCategory> categories();

    /** 模板效果榜（按转化/曝光/使用量排序） */
    List<TemplateEffectVO> effectRanking(int limit);

    /** 单个模板效果聚合 */
    TemplateEffectVO effectOf(Long templateId);

    // -------- 管理端 --------

    /** 全部模板列表(含待审核) */
    List<MarketTemplate> listAll(String category, String status, String keyword);

    /** 创建模板 */
    Long create(MarketTemplateCreateDTO dto);

    /** 更新模板 */
    void update(Long id, MarketTemplateCreateDTO dto);

    /** 删除模板 */
    void delete(Long id);

    /** 审核上下架(status: published/rejected) */
    void updateStatus(Long id, String status);

    /** 设为推荐 */
    void toggleRecommend(Long id);

    /** 统计(总数、各分类数、各状态数) */
    Map<String, Object> stats();
}
