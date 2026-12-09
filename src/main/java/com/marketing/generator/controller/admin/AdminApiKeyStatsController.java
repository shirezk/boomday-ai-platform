package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.SysApiCallLog;
import com.marketing.generator.mapper.SysApiCallLogMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "API Key 调用监控")
@RestController
@RequestMapping("/api/admin/api-keys/{keyId}/stats")
@SecurityRequirement(name = "Bearer JWT")
public class AdminApiKeyStatsController {

    private final SysApiCallLogMapper sysApiCallLogMapper;

    public AdminApiKeyStatsController(SysApiCallLogMapper sysApiCallLogMapper) {
        this.sysApiCallLogMapper = sysApiCallLogMapper;
    }

    @Operation(summary = "API Key 调用统计")
    @GetMapping
    public Result<Map<String, Object>> stats(@PathVariable Long keyId) {
        LocalDateTime todayStart = LocalDateTime.of(LocalDate.now(), LocalTime.MIN);
        LocalDateTime monthStart = LocalDateTime.of(LocalDate.now().withDayOfMonth(1), LocalTime.MIN);

        List<SysApiCallLog> todayLogs = sysApiCallLogMapper.selectList(
                new LambdaQueryWrapper<SysApiCallLog>()
                        .eq(SysApiCallLog::getApiKeyId, keyId)
                        .ge(SysApiCallLog::getCreateTime, todayStart));
        List<SysApiCallLog> monthLogs = sysApiCallLogMapper.selectList(
                new LambdaQueryWrapper<SysApiCallLog>()
                        .eq(SysApiCallLog::getApiKeyId, keyId)
                        .ge(SysApiCallLog::getCreateTime, monthStart));

        long todayCount = todayLogs.size();
        long monthCount = monthLogs.size();
        long todayFailed = todayLogs.stream().filter(l -> l.getSuccess() != null && l.getSuccess() == 0).count();
        long monthFailed = monthLogs.stream().filter(l -> l.getSuccess() != null && l.getSuccess() == 0).count();
        double todayFailRate = todayCount > 0 ? (double) todayFailed / todayCount * 100 : 0;
        double monthFailRate = monthCount > 0 ? (double) monthFailed / monthCount * 100 : 0;
        double avgResponseMs = monthLogs.stream()
                .filter(l -> l.getResponseMs() != null)
                .mapToInt(SysApiCallLog::getResponseMs)
                .average().orElse(0);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayCount", todayCount);
        result.put("monthCount", monthCount);
        result.put("todayFailed", todayFailed);
        result.put("monthFailed", monthFailed);
        result.put("todayFailRate", Math.round(todayFailRate * 100) / 100.0);
        result.put("monthFailRate", Math.round(monthFailRate * 100) / 100.0);
        result.put("avgResponseMs", Math.round(avgResponseMs));
        return Result.success(result);
    }
}
