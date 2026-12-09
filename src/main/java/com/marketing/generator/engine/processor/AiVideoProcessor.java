package com.marketing.generator.engine.processor;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.DouyinVideoService;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.PlatformProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;

@Component
public class AiVideoProcessor implements PlatformProcessor {

    private static final Logger log = LoggerFactory.getLogger(AiVideoProcessor.class);

    private final DouyinVideoService douyinVideoService;

    public AiVideoProcessor(DouyinVideoService douyinVideoService) {
        this.douyinVideoService = douyinVideoService;
    }

    @Override
    public String platform() {
        return "AI视频生成";
    }

    @Override
    public GenerateResult process(GenerateContext ctx) {
        if (ctx.getVideoModel() == null || ctx.getVideoModel().isBlank()) {
            throw new BusinessException(400, "请选择视频模型");
        }
        String prompt = ctx.getUserPrompt();
        if (prompt == null || prompt.isBlank()) {
            prompt = ctx.getBrand();
        }
        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "请输入视频描述提示词");
        }

        Long taskId = ctx.getTaskId();
        if (taskId == null) {
            throw new BusinessException(500, "任务ID为空，无法提交视频生成");
        }

        log.info("AI视频生成提交, taskId={}, model={}, prompt={}, duration={}, aspectRatio={}",
                taskId, ctx.getVideoModel(), prompt, ctx.getVideoDuration(), ctx.getVideoAspectRatio());

        // 异步提交视频生成任务，内部会更新 GenTask 状态为 RUNNING
        douyinVideoService.runDirectVideoGenerationAsync(taskId, ctx);

        return GenerateResult.builder()
                .platform(ctx.getPlatform())
                .content("视频生成中，请稍后查看任务状态。提示词：" + prompt)
                .taskId(String.valueOf(taskId))
                .tags(Collections.emptyList())
                .message("视频任务已提交，生成完成后将通过邮件通知")
                .build();
    }
}
