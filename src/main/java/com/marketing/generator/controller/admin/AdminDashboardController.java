package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.DashboardStatsVO;
import com.marketing.generator.entity.ChatSession;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.SystemAlert;
import com.marketing.generator.mapper.ChatSessionMapper;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.SystemAlertMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Tag(name = "仪表盘统计")
@RestController
@RequestMapping("/api/admin/dashboard")
@SecurityRequirement(name = "Bearer JWT")
public class AdminDashboardController {

    private static final String ONLINE_USERS_KEY = "online:users";
    private static final long ONLINE_TTL_MS = 300_000L;

    private final SysUserMapper sysUserMapper;
    private final GenTaskMapper genTaskMapper;
    private final SysPointsLogMapper sysPointsLogMapper;
    private final ChatSessionMapper chatSessionMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final SystemAlertMapper systemAlertMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final StringRedisTemplate stringRedisTemplate;

    public AdminDashboardController(SysUserMapper sysUserMapper,
                                    GenTaskMapper genTaskMapper,
                                    SysPointsLogMapper sysPointsLogMapper,
                                    ChatSessionMapper chatSessionMapper,
                                    SysLlmModelMapper sysLlmModelMapper,
                                    SystemAlertMapper systemAlertMapper,
                                    CreditOrderMapper creditOrderMapper,
                                    StringRedisTemplate stringRedisTemplate) {
        this.sysUserMapper = sysUserMapper;
        this.genTaskMapper = genTaskMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.chatSessionMapper = chatSessionMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.systemAlertMapper = systemAlertMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Operation(summary = "核心指标总览", description = "返回总用户/今日新增/总任务/今日任务/总收入(充值积分)/总消耗(消耗积分)")
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        Map<String, Object> result = new LinkedHashMap<>();

        Long totalUsers = sysUserMapper.selectCount(null);
        result.put("totalUsers", totalUsers != null ? totalUsers : 0L);

        LocalDateTime todayStart = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);
        Long todayNewUsers = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().ge(SysUser::getCreateTime, todayStart)
        );
        result.put("todayNewUsers", todayNewUsers != null ? todayNewUsers : 0L);

        Long totalTasks = genTaskMapper.selectCount(null);
        result.put("totalTasks", totalTasks != null ? totalTasks : 0L);

        // 今日任务数: 按 created_at(create_time) 字段筛选今日数据, 包含所有状态
        // (PENDING/RUNNING/SUCCESS/FAILED), 与 C 端工作台统计口径保持一致
        Long todayTasks = genTaskMapper.selectCount(
                new LambdaQueryWrapper<GenTask>().apply("DATE(create_time) = CURDATE()")
        );
        result.put("todayTasks", todayTasks != null ? todayTasks : 0L);

        // 实收金额 = 已支付订单金额(元)，与财务中心口径一致；充值积分单独返回用于对账
        List<CreditOrder> paidOrders = creditOrderMapper.selectList(
                new LambdaQueryWrapper<CreditOrder>().eq(CreditOrder::getStatus, "paid")
        );
        double totalRevenue = paidOrders.stream()
                .mapToDouble(o -> o.getAmount() == null ? 0.0 : o.getAmount().doubleValue())
                .sum();
        result.put("totalRevenue", Math.round(totalRevenue * 100) / 100.0);
        long totalRechargedCredits = paidOrders.stream()
                .mapToLong(o -> o.getCredits() == null ? 0L : o.getCredits().longValue())
                .sum();
        result.put("totalRechargedCredits", totalRechargedCredits);

        // 总消耗 = 消耗积分绝对值总和
        List<SysPointsLog> consumeLogs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>().eq(SysPointsLog::getType, "consume")
        );
        long totalCost = consumeLogs.stream()
                .mapToLong(l -> Math.abs(l.getChangeAmount() != null ? l.getChangeAmount() : 0))
                .sum();
        result.put("totalCost", totalCost);

        // 模型数
        Long modelCount = sysLlmModelMapper.selectCount(null);
        result.put("modelCount", modelCount != null ? modelCount : 0L);

        // 活跃告警数
        Long activeAlertCount = systemAlertMapper.selectCount(
                new LambdaQueryWrapper<SystemAlert>().eq(SystemAlert::getStatus, "active")
        );
        result.put("activeAlertCount", activeAlertCount != null ? activeAlertCount : 0L);

        // KPI 补充：任务成功率、近7天活跃用户，以及后端计算的环比
        Long successCount = genTaskMapper.selectCount(
                new LambdaQueryWrapper<GenTask>().eq(GenTask::getStatus, "SUCCESS"));
        Long failedCount = genTaskMapper.selectCount(
                new LambdaQueryWrapper<GenTask>().eq(GenTask::getStatus, "FAILED"));
        long success = successCount == null ? 0L : successCount;
        long failed = failedCount == null ? 0L : failedCount;
        double successRate = success + failed == 0 ? 0.0 : success * 100.0 / (success + failed);
        result.put("successRate", Math.round(successRate * 10) / 10.0);

        LocalDateTime weekStart = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);
        LocalDateTime prevWeekStart = LocalDateTime.of(LocalDate.now().minusDays(13), LocalTime.MIN);
        long activeUsers = countActiveUsers(weekStart, null);
        long prevActiveUsers = countActiveUsers(prevWeekStart, weekStart);
        result.put("activeUsers", activeUsers);
        result.put("activeUserGrowth", growthRate(activeUsers, prevActiveUsers));

        // 收入环比：近 7 天 vs 前 7 天（按支付时间归集）
        double revenueThisWeek = sumPaidAmount(paidOrders, weekStart, null);
        double revenuePrevWeek = sumPaidAmount(paidOrders, prevWeekStart, weekStart);
        result.put("revenueGrowth", growthRate(revenueThisWeek, revenuePrevWeek));

        // 任务环比：今日 vs 昨日
        Long yesterdayTasks = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, LocalDateTime.of(LocalDate.now().minusDays(1), LocalTime.MIN))
                .lt(GenTask::getCreateTime, LocalDateTime.of(LocalDate.now(), LocalTime.MIN)));
        result.put("taskGrowth", growthRate(todayTasks == null ? 0L : todayTasks,
                yesterdayTasks == null ? 0L : yesterdayTasks));

        return Result.success(result);
    }

    private long countActiveUsers(LocalDateTime start, LocalDateTime end) {
        LambdaQueryWrapper<GenTask> wrapper = new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, start);
        if (end != null) {
            wrapper.lt(GenTask::getCreateTime, end);
        }
        return genTaskMapper.selectList(wrapper).stream()
                .map(GenTask::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .count();
    }

    private double sumPaidAmount(List<CreditOrder> orders, LocalDateTime start, LocalDateTime end) {
        return orders.stream()
                .filter(o -> o.getPaidAt() != null && !o.getPaidAt().isBefore(start))
                .filter(o -> end == null || o.getPaidAt().isBefore(end))
                .mapToDouble(o -> o.getAmount() == null ? 0.0 : o.getAmount().doubleValue())
                .sum();
    }

    private double growthRate(double current, double previous) {
        if (previous <= 0) {
            return current > 0 ? 100.0 : 0.0;
        }
        double rate = (current - previous) * 100.0 / previous;
        return Math.round(rate * 10) / 10.0;
    }

    @Operation(summary = "任务趋势", description = "近30天每日任务数趋势")
    @GetMapping("/task-trend")
    public Result<Map<String, Object>> taskTrend() {
        LocalDateTime since = LocalDateTime.of(LocalDate.now().minusDays(29), LocalTime.MIN);
        List<GenTask> tasks = genTaskMapper.selectList(
                new LambdaQueryWrapper<GenTask>().ge(GenTask::getCreateTime, since)
        );
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        Map<String, Long> countByDate = tasks.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getCreateTime().toLocalDate().format(dayFmt),
                        Collectors.counting()
                ));
        List<String> dates = new ArrayList<>();
        List<Long> counts = new ArrayList<>();
        for (int i = 29; i >= 0; i--) {
            String d = LocalDate.now().minusDays(i).format(dayFmt);
            dates.add(d);
            counts.add(countByDate.getOrDefault(d, 0L));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dates", dates);
        result.put("counts", counts);
        return Result.success(result);
    }

    @Operation(summary = "模型健康状态", description = "各模型状态及平均响应时间")
    @GetMapping("/model-health")
    public Result<List<Map<String, Object>>> modelHealth() {
        List<SysLlmModel> models = sysLlmModelMapper.selectList(null);
        List<Map<String, Object>> result = models.stream().map(m -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", m.getId());
            item.put("name", m.getName());
            item.put("code", m.getCode());
            item.put("provider", m.getProvider());
            item.put("modelType", m.getModelType());
            item.put("enabled", m.getEnabled());
            String status = m.getLastHealthStatus();
            item.put("healthStatus", status != null ? status : "unknown");
            item.put("avgResponseMs", m.getAvgResponseMs() != null ? m.getAvgResponseMs() : 0);
            item.put("lastHealthTime", m.getLastHealthTime());
            return item;
        }).collect(Collectors.toList());
        return Result.success(result);
    }

    @Operation(summary = "队列状态", description = "任务队列待处理/失败/今日成功数量")
    @GetMapping("/queue-status")
    public Result<Map<String, Object>> queueStatus() {
        Map<String, Object> result = new LinkedHashMap<>();
        LocalDateTime todayStart = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);

        Long pending = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .in(GenTask::getStatus, "PENDING", "RUNNING"));
        Long failed = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getStatus, "FAILED"));
        Long successToday = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getStatus, "SUCCESS")
                .ge(GenTask::getCreateTime, todayStart));

        result.put("pending", pending != null ? pending : 0L);
        result.put("failed", failed != null ? failed : 0L);
        result.put("successToday", successToday != null ? successToday : 0L);
        return Result.success(result);
    }

    @Operation(summary = "最近告警列表", description = "返回最近 10 条告警")
    @GetMapping("/alerts")
    public Result<List<SystemAlert>> alerts() {
        List<SystemAlert> list = systemAlertMapper.selectList(
                new LambdaQueryWrapper<SystemAlert>()
                        .orderByDesc(SystemAlert::getCreateTime)
                        .last("LIMIT 10")
        );
        return Result.success(list != null ? list : Collections.emptyList());
    }

    @Operation(summary = "获取仪表盘统计数据", description = "返回用户总数、今日任务数、积分总额、模型调用次数")
    @GetMapping("/stats")
    public Result<DashboardStatsVO> stats() {
        DashboardStatsVO vo = new DashboardStatsVO();

        Long userCount = sysUserMapper.selectCount(null);
        vo.setUserCount(userCount != null ? userCount : 0L);

        // 今日任务数: 按 created_at(create_time) 字段筛选今日数据, 包含所有状态
        // (PENDING/RUNNING/SUCCESS/FAILED), 与 C 端工作台统计口径保持一致
        Long todayTaskCount = genTaskMapper.selectCount(
                new LambdaQueryWrapper<GenTask>().apply("DATE(create_time) = CURDATE()")
        );
        vo.setTodayTaskCount(todayTaskCount != null ? todayTaskCount : 0L);

        java.util.List<SysUser> users = sysUserMapper.selectList(null);
        long pointsSum = users.stream()
                .mapToLong(u -> u.getPoints() != null ? u.getPoints() : 0)
                .sum();
        vo.setTotalPoints(pointsSum);

        Long modelCallCount = sysPointsLogMapper.selectCount(
                new LambdaQueryWrapper<SysPointsLog>().eq(SysPointsLog::getType, "consume")
        );
        vo.setModelCallCount(modelCallCount != null ? modelCallCount : 0L);

        // 真实环比趋势：近 7 天 vs 前 7 天；今日任务 vs 昨日任务
        LocalDateTime weekStart = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);
        LocalDateTime prevWeekStart = LocalDateTime.of(LocalDate.now().minusDays(13), LocalTime.MIN);
        long newUsersThisWeek = countUsers(weekStart, null);
        long newUsersPrevWeek = countUsers(prevWeekStart, weekStart);
        vo.setUserGrowth(growthRate(newUsersThisWeek, newUsersPrevWeek));

        long todayTaskCountValue = todayTaskCount == null ? 0L : todayTaskCount;
        LocalDateTime yesterdayStart = LocalDateTime.of(LocalDate.now().minusDays(1), LocalTime.MIN);
        Long yesterdayTaskCount = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, yesterdayStart)
                .lt(GenTask::getCreateTime, LocalDateTime.of(LocalDate.now(), LocalTime.MIN)));
        vo.setTaskGrowth(growthRate(todayTaskCountValue, yesterdayTaskCount == null ? 0L : yesterdayTaskCount));

        long rechargeThisWeek = sumPoints("recharge", weekStart, null);
        long rechargePrevWeek = sumPoints("recharge", prevWeekStart, weekStart);
        vo.setPointsGrowth(growthRate(rechargeThisWeek, rechargePrevWeek));

        long consumeThisWeek = sumPoints("consume", weekStart, null);
        long consumePrevWeek = sumPoints("consume", prevWeekStart, weekStart);
        vo.setCallGrowth(growthRate(consumeThisWeek, consumePrevWeek));

        return Result.success(vo);
    }

    private long countUsers(LocalDateTime start, LocalDateTime end) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .ge(SysUser::getCreateTime, start);
        if (end != null) {
            wrapper.lt(SysUser::getCreateTime, end);
        }
        Long count = sysUserMapper.selectCount(wrapper);
        return count == null ? 0L : count;
    }

    private long sumPoints(String type, LocalDateTime start, LocalDateTime end) {
        LambdaQueryWrapper<SysPointsLog> wrapper = new LambdaQueryWrapper<SysPointsLog>()
                .eq(SysPointsLog::getType, type)
                .ge(SysPointsLog::getCreateTime, start);
        if (end != null) {
            wrapper.lt(SysPointsLog::getCreateTime, end);
        }
        return sysPointsLogMapper.selectList(wrapper).stream()
                .mapToLong(l -> Math.abs(l.getChangeAmount() == null ? 0 : l.getChangeAmount()))
                .sum();
    }

    /** 环比增长率（%），上期为 0 时：本期有数据记 100%，否则 0% */
    private double growthRate(long current, long previous) {
        if (previous <= 0) {
            return current > 0 ? 100.0 : 0.0;
        }
        double rate = (current - previous) * 100.0 / previous;
        return Math.round(rate * 10) / 10.0;
    }

    @Operation(summary = "模块维度统计", description = "返回各模块任务占比、各模块积分消耗占比、最近7天客服会话数及转人工率")
    @GetMapping("/module-stats")
    public Result<Map<String, Object>> moduleStats() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("moduleTaskStats", buildModuleTaskStats());
        result.put("modulePointsStats", buildModulePointsStats());
        result.put("recentChatbotSessions", buildRecentChatbotStats());
        return Result.success(result);
    }

    private List<Map<String, Object>> buildModuleTaskStats() {
        List<GenTask> tasks = genTaskMapper.selectList(null);
        Map<String, Long> grouped = tasks.stream()
                .filter(t -> t.getModule() != null)
                .collect(Collectors.groupingBy(GenTask::getModule, Collectors.counting()));
        return grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("module", e.getKey());
                    item.put("count", e.getValue());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildModulePointsStats() {
        List<SysPointsLog> logs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>().isNotNull(SysPointsLog::getModule)
        );
        Map<String, Long> grouped = logs.stream()
                .collect(Collectors.groupingBy(SysPointsLog::getModule,
                        Collectors.summingLong(l -> Math.abs(l.getChangeAmount() != null ? l.getChangeAmount() : 0))));
        return grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("module", e.getKey());
                    item.put("points", e.getValue());
                    return item;
                })
                .collect(Collectors.toList());
    }

    private Map<String, Object> buildRecentChatbotStats() {
        LocalDateTime sevenDaysAgo = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);
        List<ChatSession> sessions = chatSessionMapper.selectList(
                new LambdaQueryWrapper<ChatSession>().ge(ChatSession::getCreateTime, sevenDaysAgo)
        );
        long total = sessions.size();
        long transferred = sessions.stream()
                .filter(s -> s.getTransferredAt() != null)
                .count();
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("sessionCount", total);
        item.put("transferredCount", transferred);
        item.put("transferRate", total > 0 ? (double) transferred / total : 0.0);
        return item;
    }

    @Operation(summary = "系统状态", description = "返回系统健康百分比和在线用户数")
    @GetMapping("/system-status")
    public Result<Map<String, Object>> systemStatus() {
        Map<String, Object> result = new LinkedHashMap<>();
        // 在线用户数：Redis ZSET 中5分钟内有活跃心跳的用户
        long onlineUsers = 0;
        try {
            long now = System.currentTimeMillis();
            stringRedisTemplate.opsForZSet().removeRangeByScore(ONLINE_USERS_KEY, 0, now - ONLINE_TTL_MS);
            Long count = stringRedisTemplate.opsForZSet().zCard(ONLINE_USERS_KEY);
            onlineUsers = count != null ? count : 0;
        } catch (Exception ignored) {
        }
        result.put("onlineUsers", onlineUsers);
        // 系统健康：基于关键组件可用性计算
        double health = 100.0;
        List<String> issues = new ArrayList<>();
        try {
            Long totalUsers = sysUserMapper.selectCount(null);
            if (totalUsers == null || totalUsers == 0) {
                health -= 5;
                issues.add("用户数据异常");
            }
        } catch (Exception e) {
            health -= 20;
            issues.add("数据库异常");
        }
        try {
            long modelCount = sysLlmModelMapper.selectCount(
                    new LambdaQueryWrapper<SysLlmModel>().eq(SysLlmModel::getEnabled, 1));
            if (modelCount == 0) {
                health -= 15;
                issues.add("无可用AI模型");
            }
        } catch (Exception e) {
            health -= 10;
            issues.add("模型配置异常");
        }
        try {
            stringRedisTemplate.opsForValue().get("health:probe");
        } catch (Exception e) {
            health -= 15;
            issues.add("Redis异常");
        }
        try {
            long activeAlerts = systemAlertMapper.selectCount(
                    new LambdaQueryWrapper<SystemAlert>().eq(SystemAlert::getStatus, "active"));
            if (activeAlerts > 0) {
                health -= Math.min(20, activeAlerts * 5);
                issues.add("活跃告警 " + activeAlerts + " 条");
            }
        } catch (Exception ignored) {
        }
        health = Math.max(0, Math.min(100, health));
        result.put("healthPercent", Math.round(health * 10) / 10.0);
        result.put("issues", issues);
        return Result.success(result);
    }
}
