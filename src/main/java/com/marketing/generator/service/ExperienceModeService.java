package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.ExperienceUsage;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.ExperienceUsageMapper;
import com.marketing.generator.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 体验/正式模式控制：
 * <ul>
 *   <li>正式模式禁用模拟支付，避免公开体验时被"免费开通"。</li>
 *   <li>体验模式对文本/图片/视频生成做每日调用次数限制，与会员等级无关，
 *       最高等级会员同样受限，防止高成本接口被滥用。</li>
 * </ul>
 * 模式与限额均在管理后台「配置中心 → 系统参数」中配置，存于 sys_config。
 */
@Service
public class ExperienceModeService {

    public static final String CATEGORY_TEXT = "text";
    public static final String CATEGORY_IMAGE = "image";
    public static final String CATEGORY_VIDEO = "video";

    public static final String MODE_EXPERIENCE = "experience";
    public static final String MODE_PRODUCTION = "production";

    // 配置键与 sys_config 种子数据、管理后台「配置中心」表单保持一致（无前缀）
    private static final String KEY_RUN_MODE = "runMode";
    private static final String KEY_TEXT_LIMIT = "experienceTextDailyLimit";
    private static final String KEY_IMAGE_LIMIT = "experienceImageDailyLimit";
    private static final String KEY_VIDEO_LIMIT = "experienceVideoDailyLimit";

    private final SysConfigService sysConfigService;
    private final ExperienceUsageMapper experienceUsageMapper;
    private final SysUserMapper sysUserMapper;

    public ExperienceModeService(SysConfigService sysConfigService,
                                 ExperienceUsageMapper experienceUsageMapper,
                                 SysUserMapper sysUserMapper) {
        this.sysConfigService = sysConfigService;
        this.experienceUsageMapper = experienceUsageMapper;
        this.sysUserMapper = sysUserMapper;
    }

    /**
     * 是否体验模式；未配置时默认体验模式，保持与历史行为一致。
     */
    public boolean isExperienceMode() {
        String mode = sysConfigService.getString(KEY_RUN_MODE, MODE_EXPERIENCE);
        return !MODE_PRODUCTION.equalsIgnoreCase(mode == null ? "" : mode.trim());
    }

    /**
     * 模拟支付入口守卫：正式模式下禁止模拟支付。
     */
    public void assertSimulatedPayAllowed() {
        if (!isExperienceMode()) {
            throw new BusinessException(403, "当前为正式模式，模拟支付已禁用，请使用在线支付");
        }
    }

    /**
     * 体验模式每日限次校验并计数；正式模式或限额为 0 时不限制。
     *
     * @param userId   当前用户
     * @param category text/image/video
     */
    public void checkAndCount(Long userId, String category) {
        check(userId, category);
        count(userId, category);
    }

    /**
     * 仅校验额度，不计数；用于请求进入时先拦截，成功后由拦截器再计数。
     */
    public void check(Long userId, String category) {
        if (userId == null || !isExperienceMode() || isUnlimited(userId)) {
            return;
        }
        int limit = limitOf(category);
        if (limit <= 0) {
            return;
        }
        int used = currentUsed(userId, category);
        if (used >= limit) {
            throw new BusinessException(429, "体验模式今日" + labelOf(category)
                    + "生成次数已用完（每日 " + limit + " 次），请明天再试");
        }
    }

    /**
     * 记录一次成功调用；失败请求不应消耗体验额度。
     */
    public void count(Long userId, String category) {
        if (userId == null || !isExperienceMode() || isUnlimited(userId)) {
            return;
        }
        if (limitOf(category) <= 0) {
            return;
        }
        experienceUsageMapper.increment(userId, LocalDate.now(), category);
    }

    private int currentUsed(Long userId, String category) {
        LocalDate today = LocalDate.now();
        ExperienceUsage usage = experienceUsageMapper.selectOne(
                new LambdaQueryWrapper<ExperienceUsage>()
                        .eq(ExperienceUsage::getUserId, userId)
                        .eq(ExperienceUsage::getUsageDate, today)
                        .eq(ExperienceUsage::getCategory, category)
                        .last("LIMIT 1"));
        return usage == null || usage.getUsedCount() == null ? 0 : usage.getUsedCount();
    }

    /**
     * 当前模式、限额与今日用量，供用户端展示与支付页判断是否展示模拟支付。
     */
    public Map<String, Object> status(Long userId) {
        boolean experience = isExperienceMode();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mode", experience ? MODE_EXPERIENCE : MODE_PRODUCTION);
        result.put("experience", experience);
        result.put("unlimited", isUnlimited(userId));

        Map<String, Integer> limits = new LinkedHashMap<>();
        limits.put(CATEGORY_TEXT, limitOf(CATEGORY_TEXT));
        limits.put(CATEGORY_IMAGE, limitOf(CATEGORY_IMAGE));
        limits.put(CATEGORY_VIDEO, limitOf(CATEGORY_VIDEO));
        result.put("limits", limits);

        Map<String, Integer> usageMap = new LinkedHashMap<>();
        usageMap.put(CATEGORY_TEXT, 0);
        usageMap.put(CATEGORY_IMAGE, 0);
        usageMap.put(CATEGORY_VIDEO, 0);
        if (userId != null) {
            List<ExperienceUsage> rows = experienceUsageMapper.selectList(
                    new LambdaQueryWrapper<ExperienceUsage>()
                            .eq(ExperienceUsage::getUserId, userId)
                            .eq(ExperienceUsage::getUsageDate, LocalDate.now()));
            if (rows != null) {
                for (ExperienceUsage row : rows) {
                    if (row.getCategory() != null) {
                        usageMap.put(row.getCategory(),
                                row.getUsedCount() == null ? 0 : row.getUsedCount());
                    }
                }
            }
        }
        result.put("usage", usageMap);
        return result;
    }

    /**
     * 指定用户是否已取消体验模式限次（管理后台「用户管理」配置）。
     */
    private boolean isUnlimited(Long userId) {
        if (userId == null) {
            return false;
        }
        SysUser user = sysUserMapper.selectById(userId);
        return user != null && Integer.valueOf(1).equals(user.getExperienceUnlimited());
    }

    private int limitOf(String category) {
        return switch (category == null ? "" : category) {
            case CATEGORY_IMAGE -> sysConfigService.getInt(KEY_IMAGE_LIMIT, 10);
            case CATEGORY_VIDEO -> sysConfigService.getInt(KEY_VIDEO_LIMIT, 3);
            default -> sysConfigService.getInt(KEY_TEXT_LIMIT, 30);
        };
    }

    private String labelOf(String category) {
        return switch (category == null ? "" : category) {
            case CATEGORY_IMAGE -> "图片";
            case CATEGORY_VIDEO -> "视频";
            default -> "文本";
        };
    }
}
