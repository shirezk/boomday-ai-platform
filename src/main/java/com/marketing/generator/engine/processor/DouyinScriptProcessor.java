package com.marketing.generator.engine.processor;

import com.marketing.generator.dto.DouyinScript;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.engine.GenerateContext;
import com.marketing.generator.engine.DouyinVideoService;
import com.marketing.generator.engine.OutputFormatter;
import com.marketing.generator.engine.PlatformProcessor;
import com.marketing.generator.engine.PromptComposer;
import com.marketing.generator.engine.VideoScriptParser;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.service.LlmDispatchService;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class DouyinScriptProcessor implements PlatformProcessor {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final LlmDispatchService llmDispatchService;
    private final DouyinVideoService douyinVideoService;
    private final GenTaskMapper genTaskMapper;
    private final PromptComposer promptComposer;

    public DouyinScriptProcessor(LlmDispatchService llmDispatchService,
                                 DouyinVideoService douyinVideoService,
                                 GenTaskMapper genTaskMapper,
                                 PromptComposer promptComposer) {
        this.llmDispatchService = llmDispatchService;
        this.douyinVideoService = douyinVideoService;
        this.genTaskMapper = genTaskMapper;
        this.promptComposer = promptComposer;
    }

    @Override
    public String platform() {
        return "抖音";
    }

    @Override
    public GenerateResult process(GenerateContext ctx) {
        // 视频脚本页只生成脚本，不创建视频任务；强制走 Markdown 分镜模板，避免输出无分镜的自由文本
        if ("video_script".equals(ctx.getTaskType())) {
            String script = douyinVideoService.generateScriptMarkdown(ctx);
            String header = "# " + (ctx.getPlatform() == null ? "抖音" : ctx.getPlatform()) + "短视频脚本\n"
                    + "品牌/主题：" + (ctx.getBrand() == null ? "" : ctx.getBrand()) + "\n"
                    + "生成时间：" + LocalDateTime.now().format(TIME_FMT) + "\n\n---\n\n";
            return GenerateResult.builder()
                    .platform(ctx.getPlatform())
                    .content(header + script)
                    .build();
        }

        String videoModel = ctx.getVideoModel();
        if (videoModel == null || videoModel.isEmpty() || "不生成视频".equals(videoModel)) {
            String[] su = promptComposer.compose(ctx);
            String content = llmDispatchService.chat(ctx.getLlmModel(), su[0], su[1]);
            String formatted = OutputFormatter.format("抖音", content, ctx.getBrand());
            return GenerateResult.builder()
                    .platform(ctx.getPlatform())
                    .content(formatted)
                    .build();
        }

        DouyinScript script = douyinVideoService.generateScript(ctx);

        GenTask task = new GenTask();
        task.setUserId(ctx.getUserId());
        task.setPlatform(ctx.getPlatform());
        task.setBrand(ctx.getBrand());
        task.setHotTopic(ctx.getHotTopic());
        task.setVideoModel(videoModel);
        task.setWithImage(Boolean.TRUE.equals(ctx.getWithImage()) ? 1 : 0);
        task.setStatus("RUNNING");
        task.setCreateTime(LocalDateTime.now());
        genTaskMapper.insert(task);

        Long taskId = task.getId();
        douyinVideoService.runVideoGenerationAsync(taskId, ctx);

        return GenerateResult.builder()
                .platform(ctx.getPlatform())
                .taskId(String.valueOf(taskId))
                .scriptTitle(script.getTitle())
                .scriptContent(script.getScriptContent())
                .tags(script.getTags())
                .content(VideoScriptParser.toMarkdown(script))
                .build();
    }
}
