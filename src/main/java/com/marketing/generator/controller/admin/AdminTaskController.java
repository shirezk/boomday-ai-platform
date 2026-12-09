package com.marketing.generator.controller.admin;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.TaskPageQuery;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.scheduler.VideoStatusScheduler;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.TaskQueueService;
import com.marketing.generator.service.TaskRetryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Tag(name = "任务审计")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/tasks")
public class AdminTaskController {

    private final GenTaskService genTaskService;
    private final GenTaskMapper genTaskMapper;
    private final VideoStatusScheduler videoStatusScheduler;
    private final TaskQueueService taskQueueService;
    private final TaskRetryService taskRetryService;

    public AdminTaskController(GenTaskService genTaskService, GenTaskMapper genTaskMapper,
                               VideoStatusScheduler videoStatusScheduler,
                               TaskQueueService taskQueueService,
                               TaskRetryService taskRetryService) {
        this.genTaskService = genTaskService;
        this.genTaskMapper = genTaskMapper;
        this.videoStatusScheduler = videoStatusScheduler;
        this.taskQueueService = taskQueueService;
        this.taskRetryService = taskRetryService;
    }

    @Operation(summary = "分页查询全部任务", description = "管理员审计，支持按模块/平台/状态筛选")
    @GetMapping
    public Result<Page<TaskVO>> page(@ParameterObject TaskPageQuery query) {
        return Result.success(genTaskService.pageAllTasks(query));
    }

    @Operation(summary = "查询任务详情", description = "管理员查询任意任务详情及结果列表，含子任务")
    @GetMapping("/{id}")
    public Result<TaskVO> detail(@Parameter(description = "任务ID") @PathVariable Long id) {
        return Result.success(genTaskService.getTaskDetail(id));
    }

    @Operation(summary = "查询任务的子任务", description = "返回指定父任务下的所有子任务(脚本图片/视频等)")
    @GetMapping("/{id}/sub-tasks")
    public Result<List<TaskVO>> subTasks(@Parameter(description = "父任务ID") @PathVariable Long id) {
        return Result.success(genTaskService.listSubTasks(id));
    }

    @Operation(summary = "手动刷新视频任务状态", description = "管理员主动拉取第三方视频生成状态，若已完成则更新任务并触发后续流程（如邮件通知）")
    @PostMapping("/{id}/refresh-video-status")
    public Result<TaskVO> refreshVideoStatus(@Parameter(description = "任务ID") @PathVariable Long id) {
        GenTask task = genTaskMapper.selectById(id);
        if (task == null) {
            return Result.error("任务不存在: " + id);
        }
        if (task.getThirdPartyTaskId() == null || task.getThirdPartyTaskId().isBlank()) {
            return Result.error("该任务无第三方任务ID，无法刷新（可能尚未提交成功）");
        }
        if (!"RUNNING".equals(task.getStatus())) {
            return Result.success(genTaskService.getTaskDetail(id));
        }
        videoStatusScheduler.refreshTask(task);
        return Result.success(genTaskService.getTaskDetail(id));
    }

    @Operation(summary = "取消任务", description = "排队中任务立即置为已取消；运行中任务写入取消信号，由执行检查点终止")
    @PostMapping("/{id}/cancel")
    public Result<TaskVO> cancel(@Parameter(description = "任务ID") @PathVariable Long id) {
        genTaskService.getTaskDetail(id);
        taskQueueService.cancel(id);
        return Result.success(genTaskService.getTaskDetail(id));
    }

    @Operation(summary = "批量取消任务", description = "对选中的任务逐个执行取消，返回成功与失败数量")
    @PostMapping("/batch-cancel")
    public Result<Map<String, Object>> batchCancel(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(400, "请选择要取消的任务");
        }
        int success = 0;
        int failed = 0;
        for (Long id : ids) {
            try {
                taskQueueService.cancel(id);
                success++;
            } catch (Exception e) {
                failed++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("total", ids.size());
        return Result.success(result);
    }

    @Operation(summary = "重跑任务", description = "按原任务参数重新发起生成（以任务所属用户身份执行，会重新计费）")
    @PostMapping("/{id}/rerun")
    public Result<GenerateResult> rerun(@Parameter(description = "任务ID") @PathVariable Long id) {
        GenTask task = genTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(404, "任务不存在");
        }
        return Result.success(taskRetryService.retry(task.getUserId(), id));
    }

    @Operation(summary = "任务总览统计", description = "今日任务数、成功率与失败数，按全量数据统计而非当前页")
    @GetMapping("/stats-overview")
    public Result<Map<String, Object>> statsOverview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        Long todayCount = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, todayStart));
        Long successCount = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, todayStart)
                .eq(GenTask::getStatus, "SUCCESS"));
        Long failedCount = genTaskMapper.selectCount(new LambdaQueryWrapper<GenTask>()
                .ge(GenTask::getCreateTime, todayStart)
                .eq(GenTask::getStatus, "FAILED"));
        long total = todayCount == null ? 0L : todayCount;
        long success = successCount == null ? 0L : successCount;
        long failed = failedCount == null ? 0L : failedCount;
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayCount", total);
        result.put("successCount", success);
        result.put("failCount", failed);
        result.put("successRate", total > 0 ? Math.round(success * 100.0 / total) : 0);
        return Result.success(result);
    }

    @Operation(summary = "导出任务", description = "按当前筛选条件导出 CSV，最多 10000 条")
    @GetMapping("/export")
    public void export(@ParameterObject TaskPageQuery query, HttpServletResponse response) throws IOException {
        List<GenTask> tasks = genTaskService.listForExport(query, 10000);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=" + URLEncoder.encode("tasks.csv", StandardCharsets.UTF_8));
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("ID,用户ID,模块,任务类型,平台,品牌,状态,大模型,错误信息,创建时间,完成时间");
        for (GenTask task : tasks) {
            writer.println(String.join(",",
                    csv(task.getId()), csv(task.getUserId()), csv(task.getModule()),
                    csv(task.getTaskType()), csv(task.getPlatform()), csv(task.getBrand()),
                    csv(task.getStatus()), csv(task.getLlmModel()),
                    csv(task.getErrorMsg() != null ? task.getErrorMsg() : task.getLastError()),
                    csv(task.getCreateTime() == null ? null : task.getCreateTime().format(formatter)),
                    csv(task.getFinishTime() == null ? null : task.getFinishTime().format(formatter))));
        }
        writer.flush();
    }

    private static String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    @Operation(summary = "按模块统计任务数", description = "返回各模块任务数及总数")
    @GetMapping("/stats-by-module")
    public Result<Map<String, Object>> statsByModule() {
        List<GenTask> tasks = genTaskMapper.selectList(null);
        Map<String, Long> grouped = tasks.stream()
                .filter(t -> t.getModule() != null)
                .collect(Collectors.groupingBy(GenTask::getModule, Collectors.counting()));
        List<Map<String, Object>> modules = grouped.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("module", e.getKey());
                    item.put("count", e.getValue());
                    return item;
                })
                .collect(Collectors.toList());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modules", modules);
        result.put("total", (long) tasks.size());
        return Result.success(result);
    }

    @Operation(summary = "按状态统计任务数", description = "返回各状态任务数及总数")
    @GetMapping("/stats-by-status")
    public Result<Map<String, Object>> statsByStatus() {
        List<GenTask> tasks = genTaskMapper.selectList(null);
        Map<String, Long> grouped = tasks.stream()
                .filter(t -> t.getStatus() != null)
                .collect(Collectors.groupingBy(GenTask::getStatus, Collectors.counting()));
        List<Map<String, Object>> statuses = grouped.entrySet().stream()
                .map(e -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("status", e.getKey());
                    item.put("count", e.getValue());
                    return item;
                })
                .collect(Collectors.toList());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("statuses", statuses);
        result.put("total", (long) tasks.size());
        return Result.success(result);
    }
}
