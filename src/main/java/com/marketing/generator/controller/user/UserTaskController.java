package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.TaskPageQuery;
import com.marketing.generator.dto.TaskVO;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PublishService;
import com.marketing.generator.service.TaskQueueService;
import com.marketing.generator.service.TaskRetryService;
import com.marketing.generator.service.VideoStudioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Tag(name = "用户任务历史")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/tasks")
public class UserTaskController {

    private final GenTaskService genTaskService;
    private final TaskQueueService taskQueueService;
    private final VideoStudioService videoStudioService;
    private final PublishService publishService;
    private final TaskRetryService taskRetryService;

    public UserTaskController(GenTaskService genTaskService, TaskQueueService taskQueueService,
                              VideoStudioService videoStudioService, PublishService publishService,
                              TaskRetryService taskRetryService) {
        this.genTaskService = genTaskService;
        this.taskQueueService = taskQueueService;
        this.videoStudioService = videoStudioService;
        this.publishService = publishService;
        this.taskRetryService = taskRetryService;
    }

    @Operation(summary = "分页查询本人任务历史", description = "按当前登录用户ID过滤，支持按平台/状态筛选")
    @GetMapping
    public Result<Page<TaskVO>> page(@ParameterObject TaskPageQuery query) {
        Page<TaskVO> page = genTaskService.pageUserTasks(SecurityUtil.currentUserId(), query);
        // 分镜视频任务在第三方完成后回写状态，避免任务历史长期停留在执行中
        videoStudioService.reconcileShotTaskStatus(page.getRecords());
        return Result.success(page);
    }

    @Operation(summary = "查询本人任务详情", description = "返回任务信息及结果列表，校验任务归属")
    @GetMapping("/{id}")
    public Result<TaskVO> detail(@Parameter(description = "任务ID") @PathVariable Long id) {
        return Result.success(genTaskService.getUserTask(SecurityUtil.currentUserId(), id));
    }

    @Operation(summary = "查询任务的子任务", description = "返回指定父任务下的所有子任务(脚本图片/视频等)")
    @GetMapping("/{id}/sub-tasks")
    public Result<List<TaskVO>> subTasks(@Parameter(description = "父任务ID") @PathVariable Long id) {
        return Result.success(genTaskService.listSubTasks(id));
    }

    @Operation(summary = "取消本人任务", description = "排队中任务立即置为已取消；运行中任务写入取消信号，由执行检查点终止")
    @PostMapping("/{id}/cancel")
    public Result<TaskVO> cancel(@Parameter(description = "任务ID") @PathVariable Long id) {
        Long userId = SecurityUtil.currentUserId();
        // 先校验任务归属，非本人任务会抛出业务异常
        genTaskService.getUserTask(userId, id);
        // 发布类任务还需要终止关联发布流，避免任务取消后调度器继续发布
        boolean flowCancelled = publishService.cancelByTaskId(id, userId);
        try {
            taskQueueService.cancel(id);
        } catch (Exception e) {
            if (!flowCancelled) {
                throw e;
            }
            // 发布流已取消，任务状态可能已是终态，这里不再阻断取消结果
        }
        return Result.success(genTaskService.getUserTask(userId, id));
    }

    @Operation(summary = "重跑任务", description = "复用任务创建时的请求参数重新发起生成，会重新校验权限与余额并再次扣费")
    @PostMapping("/{id}/retry")
    public Result<GenerateResult> retry(@Parameter(description = "任务ID") @PathVariable Long id) {
        return Result.success(taskRetryService.retry(SecurityUtil.currentUserId(), id));
    }

    @Operation(summary = "批量取消任务", description = "最多 50 个；逐个校验归属并复用单个任务的取消逻辑，单条失败不影响其余任务")
    @PostMapping("/batch-cancel")
    public Result<Map<String, Object>> batchCancel(@RequestBody BatchCancelRequest request) {
        Long userId = SecurityUtil.currentUserId();
        List<Long> rawIds = request == null ? null : request.getIds();
        if (rawIds == null || rawIds.isEmpty()) {
            throw new BusinessException(400, "请选择要取消的任务");
        }
        // 去重并保持前端勾选顺序，避免同一任务被重复取消
        LinkedHashSet<Long> ids = new LinkedHashSet<>(rawIds);
        if (ids.size() > 50) {
            throw new BusinessException(400, "单次最多取消 50 个任务");
        }
        int successCount = 0;
        List<Map<String, Object>> details = new ArrayList<>(ids.size());
        for (Long taskId : ids) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", taskId);
            try {
                if (taskId == null) {
                    throw new BusinessException(400, "任务ID不能为空");
                }
                // 逐个校验归属，非本人任务会抛出业务异常
                genTaskService.getUserTask(userId, taskId);
                // 与单个取消接口保持一致：先终止关联发布流，再写入任务取消信号
                boolean flowCancelled = publishService.cancelByTaskId(taskId, userId);
                try {
                    taskQueueService.cancel(taskId);
                } catch (Exception e) {
                    if (!flowCancelled) {
                        throw e;
                    }
                    // 发布流已取消时任务可能已是终态，这里按成功处理
                }
                item.put("success", true);
                item.put("message", "已取消");
                successCount++;
            } catch (Exception e) {
                item.put("success", false);
                item.put("message", e.getMessage() == null ? "取消失败" : e.getMessage());
            }
            details.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("successCount", successCount);
        result.put("failCount", ids.size() - successCount);
        result.put("details", details);
        return Result.success(result);
    }

    @Operation(summary = "导出任务历史", description = "按列表筛选条件导出 UTF-8 BOM CSV，最多 1000 条")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@ParameterObject TaskPageQuery query) {
        Long userId = SecurityUtil.currentUserId();
        // 导出固定取第一页且最多 1000 条，同时不返回结果明细以减小查询开销
        query.setCurrent(1L);
        query.setSize(1000L);
        query.setIncludeResults(false);
        Page<TaskVO> page = genTaskService.pageUserTasks(userId, query);
        List<TaskVO> records = page.getRecords() == null ? Collections.emptyList() : page.getRecords();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        StringBuilder csv = new StringBuilder();
        // UTF-8 BOM 让 Excel 正确识别中文
        csv.append('\uFEFF');
        csv.append("id,module,taskType,platform,brand,status,errorMsg,createTime,finishTime,refundedPoints\n");
        for (TaskVO task : records) {
            csv.append(csvCell(task.getId())).append(',')
                    .append(csvCell(task.getModule())).append(',')
                    .append(csvCell(task.getTaskType())).append(',')
                    .append(csvCell(task.getPlatform())).append(',')
                    .append(csvCell(task.getBrand())).append(',')
                    .append(csvCell(task.getStatus())).append(',')
                    .append(csvCell(task.getErrorMsg())).append(',')
                    .append(csvCell(formatDateTime(task.getCreateTime(), formatter))).append(',')
                    .append(csvCell(formatDateTime(task.getFinishTime(), formatter))).append(',')
                    .append(csvCell(task.getRefundedPoints())).append('\n');
        }
        String filename = "tasks-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private String formatDateTime(LocalDateTime time, DateTimeFormatter formatter) {
        return time == null ? null : formatter.format(time);
    }

    /**
     * CSV 单元格转义：包含逗号、引号或换行时用双引号包裹，内部引号翻倍。
     */
    private String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0
                || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }

    /**
     * 批量取消请求体：{"ids": [1,2]}。
     */
    public static class BatchCancelRequest {

        private List<Long> ids;

        public List<Long> getIds() {
            return ids;
        }

        public void setIds(List<Long> ids) {
            this.ids = ids;
        }
    }
}
