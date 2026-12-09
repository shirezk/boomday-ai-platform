package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.SysApiCallLog;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysApiCallLogMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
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

@Tag(name = "系统监控")
@RestController
@RequestMapping("/api/admin/monitor")
@SecurityRequirement(name = "Bearer JWT")
public class AdminMonitorController {

    private final SysLlmModelMapper sysLlmModelMapper;
    private final GenTaskMapper genTaskMapper;
    private final SysApiCallLogMapper sysApiCallLogMapper;

    public AdminMonitorController(SysLlmModelMapper sysLlmModelMapper,
                                  GenTaskMapper genTaskMapper,
                                  SysApiCallLogMapper sysApiCallLogMapper) {
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.genTaskMapper = genTaskMapper;
        this.sysApiCallLogMapper = sysApiCallLogMapper;
    }

    @Operation(summary = "模型健康状态")
    @GetMapping("/models/health")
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
            if (status == null) status = "unknown";
            item.put("healthStatus", status);
            item.put("lastHealthTime", m.getLastHealthTime());
            item.put("autoFallback", m.getAutoFallback());
            return item;
        }).collect(Collectors.toList());
        return Result.success(result);
    }

    @Operation(summary = "队列监控")
    @GetMapping("/queue")
    public Result<Map<String, Object>> queue() {
        Map<String, Object> result = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();

        Long pending = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .in(GenTask::getStatus, "PENDING", "RUNNING"));
        Long failed = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getStatus, "FAILED"));
        Long successToday = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getStatus, "SUCCESS")
                .ge(GenTask::getCreateTime, LocalDateTime.of(LocalDate.now(), LocalTime.MIN)));

        result.put("pending", pending != null ? pending : 0);
        result.put("failed", failed != null ? failed : 0);
        result.put("successToday", successToday != null ? successToday : 0);

        LocalDateTime weekAgo = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);
        List<GenTask> weekTasks = genTaskMapper.selectList(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, weekAgo));
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MM-dd");
        Map<String, Long> byDay = weekTasks.stream()
                .collect(Collectors.groupingBy(t -> t.getCreateTime().toLocalDate().format(dayFmt), Collectors.counting()));
        List<String> dates = new ArrayList<>();
        List<Long> counts = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String d = LocalDate.now().minusDays(i).format(dayFmt);
            dates.add(d);
            counts.add(byDay.getOrDefault(d, 0L));
        }
        result.put("trendDates", dates);
        result.put("trendCounts", counts);
        return Result.success(result);
    }

    @Operation(summary = "接口响应时间趋势")
    @GetMapping("/response-time")
    public Result<Map<String, Object>> responseTime() {
        LocalDateTime weekAgo = LocalDateTime.of(LocalDate.now().minusDays(6), LocalTime.MIN);
        List<SysApiCallLog> logs = sysApiCallLogMapper.selectList(new LambdaQueryWrapper<SysApiCallLog>()
                .ge(SysApiCallLog::getCreateTime, weekAgo));
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MM-dd");
        Map<String, List<SysApiCallLog>> byDay = logs.stream()
                .collect(Collectors.groupingBy(l -> l.getCreateTime().toLocalDate().format(dayFmt)));

        List<String> dates = new ArrayList<>();
        List<Long> avgTimes = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String d = LocalDate.now().minusDays(i).format(dayFmt);
            dates.add(d);
            List<SysApiCallLog> dayLogs = byDay.getOrDefault(d, Collections.emptyList());
            if (dayLogs.isEmpty()) {
                avgTimes.add(0L);
            } else {
                double avg = dayLogs.stream()
                        .filter(l -> l.getResponseMs() != null)
                        .mapToInt(SysApiCallLog::getResponseMs)
                        .average().orElse(0);
                avgTimes.add(Math.round(avg));
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dates", dates);
        result.put("avgTimes", avgTimes);
        return Result.success(result);
    }
}
