package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.entity.OperationLog;
import com.marketing.generator.mapper.OperationLogMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

@Tag(name = "管理后台-操作日志")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/logs")
public class AdminOperationLogController {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OperationLogMapper operationLogMapper;

    public AdminOperationLogController(OperationLogMapper operationLogMapper) {
        this.operationLogMapper = operationLogMapper;
    }

    @Operation(summary = "操作日志分页", description = "支持管理员、模块、动作、结果、关键字与日期范围筛选")
    @GetMapping
    public Result<Page<OperationLog>> list(
            @Parameter(description = "页码") @RequestParam(defaultValue = "1") long page,
            @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") long size,
            @Parameter(description = "管理员ID") @RequestParam(required = false) Long adminId,
            @Parameter(description = "模块") @RequestParam(required = false) String module,
            @Parameter(description = "操作动作") @RequestParam(required = false) String action,
            @Parameter(description = "结果 success/failure") @RequestParam(required = false) String result,
            @Parameter(description = "关键字：用户名/路径/目标ID") @RequestParam(required = false) String keyword,
            @Parameter(description = "开始日期 yyyy-MM-dd") @RequestParam(required = false) String startDate,
            @Parameter(description = "结束日期 yyyy-MM-dd") @RequestParam(required = false) String endDate) {
        LambdaQueryWrapper<OperationLog> wrapper = buildWrapper(adminId, module, action, result, keyword, startDate, endDate);
        wrapper.orderByDesc(OperationLog::getCreateTime);
        return Result.success(operationLogMapper.selectPage(new Page<>(page, size), wrapper));
    }

    @Operation(summary = "导出操作日志", description = "按当前筛选条件导出 CSV，最多 10000 条")
    @GetMapping("/export")
    public void export(
            @RequestParam(required = false) Long adminId,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            HttpServletResponse response) throws IOException {
        LambdaQueryWrapper<OperationLog> wrapper = buildWrapper(adminId, module, action, result, keyword, startDate, endDate);
        wrapper.orderByDesc(OperationLog::getCreateTime).last("LIMIT 10000");
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=" + URLEncoder.encode("operation-logs.csv", StandardCharsets.UTF_8));
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("ID,管理员ID,管理员,模块,动作,目标类型,目标ID,结果,IP,请求路径,时间");
        for (OperationLog log : operationLogMapper.selectList(wrapper)) {
            writer.println(String.join(",",
                    csv(log.getId()), csv(log.getAdminId()), csv(log.getAdminUsername()), csv(log.getModule()),
                    csv(log.getAction()), csv(log.getTargetType()), csv(log.getTargetId()), csv(log.getResult()),
                    csv(log.getIp()), csv(log.getRequestPath()),
                    csv(log.getCreateTime() == null ? "" : log.getCreateTime().format(TIME_FORMAT))));
        }
        writer.flush();
    }

    @Operation(summary = "日志详情", description = "返回单条日志完整信息(含 JSON 详情)")
    @GetMapping("/{id}")
    public Result<OperationLog> detail(@Parameter(description = "日志ID") @PathVariable Long id) {
        OperationLog log = operationLogMapper.selectById(id);
        if (log == null) {
            throw new BusinessException(404, "日志不存在");
        }
        return Result.success(log);
    }

    private LambdaQueryWrapper<OperationLog> buildWrapper(Long adminId, String module, String action,
                                                          String result, String keyword,
                                                          String startDate, String endDate) {
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<>();
        if (adminId != null) {
            wrapper.eq(OperationLog::getAdminId, adminId);
        }
        if (module != null && !module.isEmpty()) {
            wrapper.eq(OperationLog::getModule, module);
        }
        if (action != null && !action.isEmpty()) {
            wrapper.eq(OperationLog::getAction, action);
        }
        if (result != null && !result.isEmpty()) {
            wrapper.eq(OperationLog::getResult, result);
        }
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(OperationLog::getAdminUsername, value)
                    .or().like(OperationLog::getRequestPath, value)
                    .or().like(OperationLog::getTargetId, value)
                    .or().like(OperationLog::getDetail, value));
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.ge(OperationLog::getCreateTime, LocalDate.parse(startDate).atTime(LocalTime.MIN));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.le(OperationLog::getCreateTime, LocalDate.parse(endDate).atTime(LocalTime.MAX));
        }
        return wrapper;
    }

    private String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value).replace("\"", "\"\"");
        return "\"" + text + "\"";
    }
}
