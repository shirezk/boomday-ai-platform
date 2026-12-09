package com.marketing.generator.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.UserOverviewVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.MembershipBenefit;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 用户工作台概览：用聚合查询一次性返回积分、用量、任务统计与会员权益，
 * 避免首页拉取大分页数据（积分流水/任务列表）导致加载缓慢。
 */
@Service
public class UserOverviewService {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final SysUserMapper sysUserMapper;
    private final SysPointsLogMapper sysPointsLogMapper;
    private final GenTaskMapper genTaskMapper;
    private final MembershipBenefitService membershipBenefitService;

    public UserOverviewService(SysUserMapper sysUserMapper,
                               SysPointsLogMapper sysPointsLogMapper,
                               GenTaskMapper genTaskMapper,
                               MembershipBenefitService membershipBenefitService) {
        this.sysUserMapper = sysUserMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.genTaskMapper = genTaskMapper;
        this.membershipBenefitService = membershipBenefitService;
    }

    public UserOverviewVO summary(Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        SysUser user = sysUserMapper.selectById(userId);
        UserOverviewVO vo = new UserOverviewVO();
        vo.setPoints(user == null || user.getPoints() == null ? 0 : user.getPoints());
        int level = user == null || user.getMembershipLevel() == null ? 1 : user.getMembershipLevel();
        vo.setMembershipLevel(level);

        // 本月消耗：一条 SUM 聚合，不加载明细
        LocalDateTime monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay();
        List<Map<String, Object>> sumRows = sysPointsLogMapper.selectMaps(new QueryWrapper<SysPointsLog>()
                .select("IFNULL(SUM(ABS(change_amount)), 0) AS total")
                .eq("user_id", userId)
                .eq("type", "consume")
                .ge("create_time", monthStart));
        vo.setMonthConsumed(sumRows.isEmpty() ? 0 : toInt(sumRows.get(0).get("total")));

        // 任务总数与成功率：按状态分组聚合
        List<Map<String, Object>> statusRows = genTaskMapper.selectMaps(new QueryWrapper<GenTask>()
                .select("status", "COUNT(*) AS cnt")
                .eq("user_id", userId)
                .groupBy("status"));
        long total = 0;
        long success = 0;
        for (Map<String, Object> row : statusRows) {
            long cnt = row.get("cnt") == null ? 0 : ((Number) row.get("cnt")).longValue();
            total += cnt;
            if ("SUCCESS".equals(String.valueOf(row.get("status")))) {
                success = cnt;
            }
        }
        vo.setTaskTotal(total);
        vo.setSuccessRate(total == 0 ? 0 : (int) Math.round(success * 100.0 / total));

        MembershipBenefit benefit = membershipBenefitService.getByLevel(level);
        if (benefit == null) {
            vo.setFeatureCount(0);
            vo.setModelCount(0);
            vo.setDiscount(BigDecimal.ONE);
            vo.setMonthlyCredits(0);
        } else {
            vo.setFeatureCount(countJsonArray(benefit.getPermissionCodes()));
            vo.setModelCount(countJsonArray(benefit.getModelIds()));
            vo.setDiscount(benefit.getDiscount() == null ? BigDecimal.ONE : benefit.getDiscount());
            vo.setMonthlyCredits(benefit.getMonthlyCredits() == null ? 0 : benefit.getMonthlyCredits());
        }
        return vo;
    }

    private int toInt(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private int countJsonArray(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        try {
            List<?> list = JSON.readValue(raw, new TypeReference<List<Object>>() {});
            return list == null ? 0 : list.size();
        } catch (Exception e) {
            return 0;
        }
    }
}
