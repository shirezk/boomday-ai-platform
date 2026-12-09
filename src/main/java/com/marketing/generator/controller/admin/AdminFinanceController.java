package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.SysConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 财务中心
 */
@Tag(name = "管理后台-财务中心")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/finance")
public class AdminFinanceController {

    private final SysPointsLogMapper sysPointsLogMapper;
    private final CreditOrderMapper creditOrderMapper;
    private final SysUserMapper sysUserMapper;
    private final SysConfigService sysConfigService;

    public AdminFinanceController(SysPointsLogMapper sysPointsLogMapper,
                                  CreditOrderMapper creditOrderMapper,
                                  SysUserMapper sysUserMapper,
                                  SysConfigService sysConfigService) {
        this.sysPointsLogMapper = sysPointsLogMapper;
        this.creditOrderMapper = creditOrderMapper;
        this.sysUserMapper = sysUserMapper;
        this.sysConfigService = sysConfigService;
    }

    @Operation(summary = "财务概览", description = "总收入、今日收入、积分消耗与最近充值记录，全部取真实数据")
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        List<CreditOrder> paidOrders = creditOrderMapper.selectList(
                new LambdaQueryWrapper<CreditOrder>()
                        .eq(CreditOrder::getStatus, "paid")
                        .isNotNull(CreditOrder::getPaidAt)
        );
        LocalDateTime todayStart = LocalDate.now().atTime(LocalTime.MIN);
        LocalDateTime todayEnd = LocalDate.now().atTime(LocalTime.MAX);
        double totalIncome = paidOrders.stream()
                .mapToDouble(o -> o.getAmount() == null ? 0.0 : o.getAmount())
                .sum();
        double todayIncome = paidOrders.stream()
                .filter(o -> !o.getPaidAt().isBefore(todayStart) && !o.getPaidAt().isAfter(todayEnd))
                .mapToDouble(o -> o.getAmount() == null ? 0.0 : o.getAmount())
                .sum();
        long todayOrderCount = paidOrders.stream()
                .filter(o -> !o.getPaidAt().isBefore(todayStart) && !o.getPaidAt().isAfter(todayEnd))
                .count();

        // 积分消耗量与充值量（真实流水汇总）
        List<SysPointsLog> pointLogs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>()
                        .in(SysPointsLog::getType, "recharge", "consume")
        );
        long creditsConsumed = pointLogs.stream()
                .filter(l -> "consume".equals(l.getType()))
                .mapToLong(l -> Math.abs(l.getChangeAmount() != null ? l.getChangeAmount() : 0))
                .sum();
        long creditsRecharged = pointLogs.stream()
                .filter(l -> "recharge".equals(l.getType()))
                .mapToLong(l -> Math.abs(l.getChangeAmount() != null ? l.getChangeAmount() : 0))
                .sum();

        // 最近 10 条已支付订单
        List<CreditOrder> recent = creditOrderMapper.selectList(
                new LambdaQueryWrapper<CreditOrder>()
                        .eq(CreditOrder::getStatus, "paid")
                        .isNotNull(CreditOrder::getPaidAt)
                        .orderByDesc(CreditOrder::getPaidAt)
                        .last("LIMIT 10")
        );
        Set<Long> userIds = recent.stream().map(CreditOrder::getUserId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> usernameMap = new HashMap<>();
        if (!userIds.isEmpty()) {
            List<SysUser> users = sysUserMapper.selectBatchIds(userIds);
            for (SysUser u : users) {
                usernameMap.put(u.getId(), u.getUsername());
            }
        }
        DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        List<Map<String, Object>> recentOrders = new ArrayList<>();
        for (CreditOrder o : recent) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("orderNo", o.getOrderNo());
            m.put("userId", o.getUserId());
            m.put("username", usernameMap.getOrDefault(o.getUserId(), "-"));
            m.put("planName", o.getPlanName());
            m.put("credits", o.getCredits());
            m.put("amount", round2(o.getAmount() == null ? 0.0 : o.getAmount()));
            m.put("payMethod", o.getPayMethod());
            m.put("paidAt", o.getPaidAt() != null ? o.getPaidAt().format(dtFmt) : "");
            recentOrders.add(m);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalIncome", round2(totalIncome));
        result.put("todayIncome", round2(todayIncome));
        result.put("todayOrderCount", todayOrderCount);
        result.put("totalOrderCount", (long) paidOrders.size());
        result.put("creditsConsumed", creditsConsumed);
        result.put("creditsRecharged", creditsRecharged);
        result.put("recentOrders", recentOrders);
        return Result.success(result);
    }

    @Operation(summary = "收入分析", description = "按日/月统计已支付订单金额(元),支持日期范围过滤")
    @GetMapping("/revenue")
    public Result<Map<String, Object>> revenue(
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false) String endDate,
            @Parameter(description = "统计粒度 day/month") @RequestParam(defaultValue = "month") String granularity) {
        LocalDateTime[] range = parseRange(startDate, endDate);
        List<CreditOrder> orders = creditOrderMapper.selectList(
                new LambdaQueryWrapper<CreditOrder>()
                        .eq(CreditOrder::getStatus, "paid")
                        .isNotNull(CreditOrder::getPaidAt)
                        .ge(CreditOrder::getPaidAt, range[0])
                        .le(CreditOrder::getPaidAt, range[1])
        );
        DateTimeFormatter fmt = "day".equalsIgnoreCase(granularity)
                ? DateTimeFormatter.ofPattern("yyyy-MM-dd")
                : DateTimeFormatter.ofPattern("yyyy-MM");
        Map<String, Double> grouped = orders.stream()
                .collect(Collectors.groupingBy(
                        o -> o.getPaidAt().toLocalDate().format(fmt),
                        Collectors.summingDouble(o -> o.getAmount() == null ? 0.0 : o.getAmount())
                ));
        List<String> labels = new ArrayList<>(grouped.keySet());
        Collections.sort(labels);
        List<Double> values = labels.stream().map(grouped::get).collect(Collectors.toList());
        double total = values.stream().mapToDouble(Double::doubleValue).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("labels", labels);
        result.put("values", values);
        result.put("total", round2(total));
        result.put("granularity", granularity);
        // 明细
        List<Map<String, Object>> details = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("period", labels.get(i));
            d.put("amount", round2(values.get(i)));
            details.add(d);
        }
        result.put("details", details);
        return Result.success(result);
    }

    @Operation(summary = "成本分析", description = "按模块统计模型调用消耗积分")
    @GetMapping("/cost")
    public Result<Map<String, Object>> cost(
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false) String endDate) {
        LocalDateTime[] range = parseRange(startDate, endDate);
        List<SysPointsLog> logs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>()
                        .eq(SysPointsLog::getType, "consume")
                        .ge(SysPointsLog::getCreateTime, range[0])
                        .le(SysPointsLog::getCreateTime, range[1])
        );
        // 按模块分组
        Map<String, Long> grouped = logs.stream()
                .collect(Collectors.groupingBy(
                        l -> l.getModule() != null ? l.getModule() : "unknown",
                        Collectors.summingLong(l -> Math.abs(l.getChangeAmount() != null ? l.getChangeAmount() : 0))
                ));
        List<Map<String, Object>> items = grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("module", e.getKey());
                    m.put("cost", e.getValue());
                    return m;
                })
                .collect(Collectors.toList());
        long total = items.stream().mapToLong(m -> (Long) m.get("cost")).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total);
        return Result.success(result);
    }

    @Operation(summary = "毛利计算", description = "收入(订单实付金额) - 成本(消耗积分折算金额),按月统计")
    @GetMapping("/profit")
    public Result<Map<String, Object>> profit(
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false) String endDate) {
        LocalDateTime[] range = parseRange(startDate, endDate);
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("yyyy-MM");

        // 收入：已支付订单的实际金额（元）
        List<CreditOrder> orders = creditOrderMapper.selectList(
                new LambdaQueryWrapper<CreditOrder>()
                        .eq(CreditOrder::getStatus, "paid")
                        .isNotNull(CreditOrder::getPaidAt)
                        .ge(CreditOrder::getPaidAt, range[0])
                        .le(CreditOrder::getPaidAt, range[1])
        );
        Map<String, Double> revenueByMonth = new TreeMap<>();
        for (CreditOrder order : orders) {
            String month = order.getPaidAt().toLocalDate().format(monthFmt);
            revenueByMonth.merge(month, order.getAmount() == null ? 0.0 : order.getAmount(), Double::sum);
        }

        // 成本：消耗积分按计费比例折算为元
        int pointsPerYuan = sysConfigService.getInt("pointsPerYuan", 100);
        if (pointsPerYuan <= 0) {
            pointsPerYuan = 100;
        }
        List<SysPointsLog> logs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>()
                        .eq(SysPointsLog::getType, "consume")
                        .ge(SysPointsLog::getCreateTime, range[0])
                        .le(SysPointsLog::getCreateTime, range[1])
        );
        double ratio = pointsPerYuan;
        Map<String, Double> costByMonth = new TreeMap<>();
        for (SysPointsLog l : logs) {
            String month = l.getCreateTime().toLocalDate().format(monthFmt);
            long points = Math.abs(l.getChangeAmount() == null ? 0 : l.getChangeAmount());
            costByMonth.merge(month, points / ratio, Double::sum);
        }

        Set<String> months = new TreeSet<>();
        months.addAll(revenueByMonth.keySet());
        months.addAll(costByMonth.keySet());
        List<String> labels = new ArrayList<>(months);
        List<Double> revenues = labels.stream().map(m -> round2(revenueByMonth.getOrDefault(m, 0.0))).collect(Collectors.toList());
        List<Double> costs = labels.stream().map(m -> round2(costByMonth.getOrDefault(m, 0.0))).collect(Collectors.toList());
        List<Double> profits = new ArrayList<>();
        for (int i = 0; i < labels.size(); i++) {
            profits.add(round2(revenues.get(i) - costs.get(i)));
        }
        double totalRevenue = revenues.stream().mapToDouble(Double::doubleValue).sum();
        double totalCost = costs.stream().mapToDouble(Double::doubleValue).sum();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("labels", labels);
        result.put("revenues", revenues);
        result.put("costs", costs);
        result.put("profits", profits);
        result.put("totalRevenue", round2(totalRevenue));
        result.put("totalCost", round2(totalCost));
        result.put("totalProfit", round2(totalRevenue - totalCost));
        return Result.success(result);
    }

    @Operation(summary = "账单导出", description = "导出 CSV 格式账单数据")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false) String endDate) {
        LocalDateTime[] range = parseRange(startDate, endDate);
        List<SysPointsLog> logs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>()
                        .ge(SysPointsLog::getCreateTime, range[0])
                        .le(SysPointsLog::getCreateTime, range[1])
                        .in(SysPointsLog::getType, "recharge", "consume")
                        .orderByDesc(SysPointsLog::getCreateTime)
        );
        DateTimeFormatter dtFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        StringBuilder sb = new StringBuilder();
        sb.append("\uFEFF"); // BOM 头,确保 Excel 正确识别 UTF-8
        sb.append("ID,用户ID,类型,变动金额,模块,关联模型,备注,时间\n");
        for (SysPointsLog l : logs) {
            sb.append(l.getId()).append(',')
                    .append(l.getUserId()).append(',')
                    .append(l.getType()).append(',')
                    .append(l.getChangeAmount() != null ? l.getChangeAmount() : 0).append(',')
                    .append(escapeCsv(l.getModule())).append(',')
                    .append(escapeCsv(l.getRefLlmModel())).append(',')
                    .append(escapeCsv(l.getRemark())).append(',')
                    .append(l.getCreateTime() != null ? l.getCreateTime().format(dtFmt) : "")
                    .append('\n');
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv;charset=UTF-8"));
        String filename = "billing_" + LocalDate.now() + ".csv";
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
        return new ResponseEntity<>(bytes, headers, org.springframework.http.HttpStatus.OK);
    }

    /** 解析日期范围,默认最近 90 天 */
    private LocalDateTime[] parseRange(String startDate, String endDate) {
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        LocalDateTime start = LocalDate.now().minusDays(90).atTime(LocalTime.MIN);
        LocalDateTime end = LocalDateTime.now();
        if (startDate != null && !startDate.isEmpty()) {
            start = LocalDate.parse(startDate, fmt).atTime(LocalTime.MIN);
        }
        if (endDate != null && !endDate.isEmpty()) {
            end = LocalDate.parse(endDate, fmt).atTime(LocalTime.MAX);
        }
        return new LocalDateTime[]{start, end};
    }

    private double round2(double value) {
        return java.math.BigDecimal.valueOf(value)
                .setScale(2, java.math.RoundingMode.HALF_UP)
                .doubleValue();
    }

    private String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
