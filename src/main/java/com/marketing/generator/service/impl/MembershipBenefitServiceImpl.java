package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.MembershipBenefit;
import com.marketing.generator.entity.SysPermission;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.MembershipBenefitMapper;
import com.marketing.generator.mapper.SysPermissionMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.SysUserPermissionMapper;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.MembershipBenefitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 会员权益统一配置服务:
 *  - 权益持久化到 membership_benefit 表 (level 唯一)
 *  - permission_codes / model_ids 以 JSON 字符串存储, Service 层用 ObjectMapper 解析
 *  - getDiscount / hasPermission 通过 sys_user.membership_level 关联查询
 */
@Slf4j
@Service
public class MembershipBenefitServiceImpl implements MembershipBenefitService {

    private static final ObjectMapper JSON = new ObjectMapper();

    /**
     * 功能码到权限码的统一映射。
     * Controller 传入的是功能码，数据库登记的是权限码，命名不一致时必须显式转换，
     * 否则付费会员会被误判为无权限。前端 useFeaturePermission 使用同一份映射。
     */
    private static final Map<String, String> FEATURE_PERMISSION_MAP = Map.ofEntries(
            Map.entry("marketing:generate", "user:marketing"),
            Map.entry("image:generate", "user:ai_image"),
            Map.entry("video:generate", "user:ai_video"),
            Map.entry("video:agent", "user:ai_video"),
            Map.entry("video:script", "user:video_script"),
            Map.entry("code_generate", "user:code_generator"),
            Map.entry("code_explain", "user:code_generator"),
            Map.entry("code_optimize", "user:code_generator"),
            Map.entry("code_comment", "user:code_generator"),
            Map.entry("code_test", "user:code_generator"),
            Map.entry("code_refactor", "user:code_generator"),
            Map.entry("code_review", "user:code_reviewer"),
            Map.entry("security_audit", "user:security_audit"),
            Map.entry("document_generate", "user:office_document"),
            Map.entry("office_summarize", "user:office_document"),
            Map.entry("office_extract", "user:office_document"),
            Map.entry("office_rewrite", "user:office_document"),
            Map.entry("office_translate", "user:office_document"),
            Map.entry("office_meeting_transcribe", "user:office_meeting"),
            Map.entry("office_meeting_summary", "user:office_meeting"),
            Map.entry("office_meeting_todos", "user:office_meeting"),
            Map.entry("office_ppt", "user:office_ppt"),
            Map.entry("canvas_animate", "user:canvas_animate"),
            Map.entry("voice_asr", "user:voice:asr"),
            Map.entry("voice_tts", "user:voice:tts"),
            Map.entry("chatbot:chat", "chatbot:use"),
            Map.entry("data_query", "data:use"),
            Map.entry("data_optimize", "data:use"),
            Map.entry("data_security_audit", "data:use"),
            Map.entry("db_design_generate", "data:use"),
            Map.entry("ai_agent_chat", "aiagent:use"),
            Map.entry("task_breakdown", "aitoearn:use"),
            Map.entry("marketing:publish", "aitoearn:use"),
            Map.entry("video_ad_agent", "user:video_script"),
            Map.entry("video_prompt_optimize", "user:video_script"),
            Map.entry("video_ecommerce_script", "user:video_script"),
            Map.entry("video_viral_analyze", "user:video_script"),
            Map.entry("image_prompt_generate", "user:ai_image"),
            Map.entry("content_optimize", "user:marketing"),
            Map.entry("ecommerce:ai_write", "user:ecommerce:product_set"),
            Map.entry("prd_generate", "user:office_document"),
            Map.entry("prd_user_stories", "user:office_document"),
            Map.entry("translate_text", "user:translate_text"),
            Map.entry("translate_document", "user:translate_document"),
            Map.entry("audit_text", "user:audit_text"),
            Map.entry("audit_image", "user:audit_image"),
            Map.entry("video:compose", "user:ai_video"),
            Map.entry("ecommerce:product_set", "user:ecommerce:product_set"),
            Map.entry("ecommerce:detail_page", "user:ecommerce:detail_page"),
            Map.entry("workflow:agent", "user:workflow:agent")
    );

    @Autowired
    private MembershipBenefitMapper benefitMapper;

    @Autowired
    private SysUserMapper sysUserMapper;

    @Autowired
    private SysUserPermissionMapper sysUserPermissionMapper;

    @Autowired
    private SysPermissionMapper sysPermissionMapper;

    @Autowired
    private FeaturePointsService featurePointsService;

    @Override
    public MembershipBenefit getByLevel(Integer level) {
        if (level == null) {
            return null;
        }
        return benefitMapper.selectOne(new LambdaQueryWrapper<MembershipBenefit>()
                .eq(MembershipBenefit::getLevel, level)
                .last("LIMIT 1"));
    }

    @Override
    public List<MembershipBenefit> getAll() {
        return benefitMapper.selectList(new LambdaQueryWrapper<MembershipBenefit>()
                .orderByAsc(MembershipBenefit::getLevel));
    }

    @Override
    public void saveOrUpdate(MembershipBenefit benefit) {
        if (benefit == null || benefit.getLevel() == null) {
            return;
        }
        MembershipBenefit existing = getByLevel(benefit.getLevel());
        if (existing != null) {
            benefit.setId(existing.getId());
            benefitMapper.updateById(benefit);
        } else {
            if (benefit.getEnabled() == null) {
                benefit.setEnabled(1);
            }
            benefitMapper.insert(benefit);
        }
        log.info("会员等级 {} 权益配置已保存", benefit.getLevel());
    }

    @Override
    public BigDecimal getDiscount(Long userId) {
        if (userId == null) {
            return BigDecimal.ONE;
        }
        Integer level = getUserLevel(userId);
        if (level == null) {
            return BigDecimal.ONE;
        }
        MembershipBenefit benefit = getByLevel(level);
        if (benefit == null || benefit.getDiscount() == null) {
            return BigDecimal.ONE;
        }
        return benefit.getDiscount();
    }

    @Override
    public List<Long> getModelIds(Integer level) {
        MembershipBenefit benefit = getByLevel(level);
        if (benefit == null) {
            return List.of();
        }
        return parseLongList(benefit.getModelIds());
    }

    @Override
    public List<String> getPermissionCodes(Integer level) {
        MembershipBenefit benefit = getByLevel(level);
        if (benefit == null) {
            return List.of();
        }
        return parseStringList(benefit.getPermissionCodes());
    }

    @Override
    public List<String> findUnknownPermissionCodes(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        Set<String> allowed = new HashSet<>(FEATURE_PERMISSION_MAP.values());
        // 已保存到权益配置中的编码视为合法，兼容历史数据
        for (MembershipBenefit benefit : getAll()) {
            allowed.addAll(parseStringList(benefit.getPermissionCodes()));
        }
        List<SysPermission> permissions = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>().eq(SysPermission::getPlatform, "用户端"));
        for (SysPermission permission : permissions) {
            if (permission.getCode() != null) {
                allowed.add(permission.getCode());
            }
        }
        return codes.stream()
                .filter(code -> code == null || code.isBlank() || !allowed.contains(code.trim()))
                .distinct()
                .collect(Collectors.toList());
    }

    @Override
    public boolean hasPermission(Long userId, String code) {
        if (userId == null || code == null || code.isEmpty()) {
            return false;
        }
        Integer level = getUserLevel(userId);
        if (level == null) {
            return false;
        }
        List<String> codes = getPermissionCodes(level);
        String permissionCode = FEATURE_PERMISSION_MAP.getOrDefault(code, code);
        return codes.contains(permissionCode) || codes.contains(code)
                || (!permissionCode.startsWith("user:") && codes.contains("user:" + permissionCode));
    }

    @Override
    public String toPermissionCode(String featureCode) {
        if (featureCode == null || featureCode.isBlank()) {
            return featureCode;
        }
        return FEATURE_PERMISSION_MAP.getOrDefault(featureCode, featureCode);
    }

    @Override
    public boolean checkFeaturePermission(Long userId, String code) {
        if (userId == null || code == null || code.isEmpty()) {
            return false;
        }
        List<String> codes = sysUserPermissionMapper.selectPermissionCodesByUserId(userId);
        if (codes == null || codes.isEmpty()) {
            return false;
        }
        // 先按统一映射把功能码转换为权限码，再兼容直接传权限码的调用方
        String permissionCode = FEATURE_PERMISSION_MAP.getOrDefault(code, code);
        if (codes.contains(permissionCode)) {
            return true;
        }
        if (codes.contains(code)) {
            return true;
        }
        // 若映射结果不是权限码(无 user: 前缀)，尝试补前缀再校验
        if (!permissionCode.startsWith("user:") && codes.contains("user:" + permissionCode)) {
            return true;
        }
        return false;
    }

    @Override
    public boolean isFeatureAvailable(Long userId, String featureCode) {
        if (userId == null || featureCode == null || featureCode.isBlank()) {
            return false;
        }
        // 1. 检查功能是否全局启用
        if (!featurePointsService.isFeatureEnabled(featureCode)) {
            return false;
        }
        // 2. 检查用户是否有该功能权限
        return checkFeaturePermission(userId, featureCode);
    }

    @Override
    public void requireFeature(Long userId, String featureCode) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (featureCode == null || featureCode.isBlank()) {
            throw new BusinessException(400, "功能编码不能为空");
        }
        // 1. 检查功能是否全局启用
        if (!featurePointsService.isFeatureEnabled(featureCode)) {
            throw new BusinessException(403, "该功能暂未开放");
        }
        // 2. 检查用户是否有该功能权限
        if (!checkFeaturePermission(userId, featureCode)) {
            throw new BusinessException(403, "当前会员等级不支持使用此功能，请升级会员");
        }
    }

    /**
     * 查询用户会员等级
     */
    private Integer getUserLevel(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            return null;
        }
        return user.getMembershipLevel();
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            log.warn("解析权限码 JSON 失败: {}", json, e);
            return List.of();
        }
    }

    private List<Long> parseLongList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<Long>>() {});
        } catch (Exception e) {
            log.warn("解析模型 ID JSON 失败: {}", json, e);
            return List.of();
        }
    }
}
