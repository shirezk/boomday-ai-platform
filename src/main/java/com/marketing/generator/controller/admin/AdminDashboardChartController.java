package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.DashboardChartVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Tag(name = "仪表盘图表")
@RestController
@RequestMapping("/api/admin/dashboard")
@SecurityRequirement(name = "Bearer JWT")
public class AdminDashboardChartController {

    private final GenTaskMapper genTaskMapper;
    private final SysPointsLogMapper sysPointsLogMapper;

    public AdminDashboardChartController(GenTaskMapper genTaskMapper,
                                         SysPointsLogMapper sysPointsLogMapper) {
        this.genTaskMapper = genTaskMapper;
        this.sysPointsLogMapper = sysPointsLogMapper;
    }

    @Operation(summary = "获取仪表盘图表数据", description = "返回平台分布饼图、模型调用趋势折线图、任务量柱状图")
    @GetMapping("/charts")
    public Result<DashboardChartVO> charts() {
        DashboardChartVO vo = new DashboardChartVO();
        LocalDateTime sevenDaysAgo = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);

        vo.setPlatformDistribution(getPlatformDistribution());
        vo.setModelCallTrend(getModelCallTrend(sevenDaysAgo));
        vo.setTaskCountTrend(getTaskCountTrend(sevenDaysAgo));
        return Result.success(vo);
    }

    private List<DashboardChartVO.PieItem> getPlatformDistribution() {
        List<GenTask> allTasks = genTaskMapper.selectList(null);
        Map<String, Long> grouped = allTasks.stream()
                .filter(t -> t.getPlatform() != null)
                .collect(Collectors.groupingBy(GenTask::getPlatform, Collectors.counting()));
        return grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new DashboardChartVO.PieItem(e.getKey(), e.getValue()))
                .collect(Collectors.toList());
    }

    private DashboardChartVO.TrendData getModelCallTrend(LocalDateTime since) {
        List<SysPointsLog> logs = sysPointsLogMapper.selectList(
                new LambdaQueryWrapper<SysPointsLog>()
                        .eq(SysPointsLog::getType, "consume")
                        .ge(SysPointsLog::getCreateTime, since)
        );
        List<String> dates = buildDateLabels(7);
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MM-dd");

        Map<String, Map<String, Long>> modelByDate = new LinkedHashMap<>();
        Set<String> modelNames = new LinkedHashSet<>();
        for (SysPointsLog log : logs) {
            String model = log.getRefLlmModel() != null ? log.getRefLlmModel() : "未知";
            String dateKey = log.getCreateTime().toLocalDate().format(dayFmt);
            modelNames.add(model);
            modelByDate.computeIfAbsent(dateKey, k -> new HashMap<>())
                    .merge(model, 1L, Long::sum);
        }

        Map<String, List<Long>> series = new LinkedHashMap<>();
        for (String model : modelNames) {
            List<Long> values = new ArrayList<>();
            for (String date : dates) {
                values.add(modelByDate.getOrDefault(date, Collections.emptyMap()).getOrDefault(model, 0L));
            }
            series.put(model, values);
        }

        DashboardChartVO.TrendData data = new DashboardChartVO.TrendData();
        data.setDates(dates);
        data.setSeries(series);
        return data;
    }

    private DashboardChartVO.TrendData getTaskCountTrend(LocalDateTime since) {
        List<GenTask> tasks = genTaskMapper.selectList(
                new LambdaQueryWrapper<GenTask>().ge(GenTask::getCreateTime, since)
        );
        List<String> dates = buildDateLabels(7);
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MM-dd");

        Map<String, Long> countByDate = tasks.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getCreateTime().toLocalDate().format(dayFmt),
                        Collectors.counting()
                ));

        List<Long> values = dates.stream()
                .map(d -> countByDate.getOrDefault(d, 0L))
                .collect(Collectors.toList());

        Map<String, List<Long>> series = new LinkedHashMap<>();
        series.put("任务量", values);

        DashboardChartVO.TrendData data = new DashboardChartVO.TrendData();
        data.setDates(dates);
        data.setSeries(series);
        return data;
    }

    private List<String> buildDateLabels(int days) {
        List<String> dates = new ArrayList<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = days - 1; i >= 0; i--) {
            dates.add(LocalDate.now().minusDays(i).format(fmt));
        }
        return dates;
    }
}
