package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.TaskFeedbackRequest;
import com.marketing.generator.service.TaskFeedbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 结果反馈：统一承接有用/无用/有错误及错误归因。
 */
@Tag(name = "结果反馈")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/feedback")
public class UserFeedbackController {

    private final TaskFeedbackService taskFeedbackService;

    public UserFeedbackController(TaskFeedbackService taskFeedbackService) {
        this.taskFeedbackService = taskFeedbackService;
    }

    @Operation(summary = "提交结果反馈", description = "rating 支持 useful/useless/error；error 时可带 reason 与 detail")
    @PostMapping("/{taskId}")
    public Result<Void> submit(
            @Parameter(description = "任务ID") @PathVariable Long taskId,
            @RequestBody(required = false) TaskFeedbackRequest request,
            @Parameter(description = "旧版反馈参数 like/dislike，兼容保留")
            @RequestParam(required = false) String feedback) {
        TaskFeedbackRequest payload = request;
        if (payload == null && StringUtils.hasText(feedback)) {
            payload = new TaskFeedbackRequest();
            payload.setRating(feedback);
        }
        taskFeedbackService.submit(SecurityUtil.currentUserId(), taskId, payload);
        return Result.success();
    }
}
