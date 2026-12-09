package com.marketing.generator.controller.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.VideoScriptResponse;
import com.marketing.generator.entity.GenTask;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.GenTaskMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.MembershipBenefitService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.VideoAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Tag(name = "视频Agent")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/video/agent")
public class VideoAgentController {

    private final VideoAgentService videoAgentService;
    private final PointsService pointsService;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final FeaturePointsService featurePointsService;
    private final MembershipBenefitService membershipBenefitService;
    private final GenTaskService genTaskService;
    private final GenTaskMapper genTaskMapper;

    public VideoAgentController(VideoAgentService videoAgentService,
                                PointsService pointsService,
                                SysLlmModelMapper sysLlmModelMapper,
                                FeaturePointsService featurePointsService,
                                MembershipBenefitService membershipBenefitService,
                                GenTaskService genTaskService,
                                GenTaskMapper genTaskMapper) {
        this.videoAgentService = videoAgentService;
        this.pointsService = pointsService;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.featurePointsService = featurePointsService;
        this.membershipBenefitService = membershipBenefitService;
        this.genTaskService = genTaskService;
        this.genTaskMapper = genTaskMapper;
    }

    @Operation(summary = "分析主题生成分镜脚本", description = "根据主题、视频模型和期望总时长，生成结构化分镜脚本")
    @PostMapping("/analyze")
    @ExperienceQuota("text")
    public Result<VideoScriptResponse> analyze(@RequestBody Map<String, Object> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }

        Long videoModelId = body.get("videoModelId") != null ? Long.valueOf(body.get("videoModelId").toString()) : null;
        String topic = Objects.toString(body.get("topic"), null);
        Integer totalDuration = body.get("totalDuration") != null ? Integer.valueOf(body.get("totalDuration").toString()) : null;
        String llmModelCode = Objects.toString(body.get("llmModelCode"), null);
        String quality = Objects.toString(body.get("quality"), null);
        Integer fps = body.get("fps") != null ? Integer.valueOf(body.get("fps").toString()) : null;
        String size = Objects.toString(body.get("size"), null);
        Boolean withAudio = body.get("withAudio") != null ? Boolean.valueOf(body.get("withAudio").toString()) : null;

        if (videoModelId == null) {
            throw new BusinessException(400, "视频模型ID不能为空");
        }
        if (topic == null || topic.isBlank()) {
            throw new BusinessException(400, "主题不能为空");
        }
        if (totalDuration == null || totalDuration <= 0) {
            throw new BusinessException(400, "视频总时长不能为空");
        }
        if (llmModelCode == null || llmModelCode.isBlank()) {
            throw new BusinessException(400, "LLM模型编码不能为空");
        }

        return Result.success(videoAgentService.analyzeTopic(userId, videoModelId, topic, totalDuration, llmModelCode,
                quality, fps, size, withAudio));
    }

    @Operation(summary = "生成分镜预览图", description = "为指定分镜生成AI预览图片，并将图片URL回写到任务内容中便于历史查看")
    @PostMapping("/generate-image")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> generateImage(@RequestBody Map<String, Object> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }

        Long videoModelId = body.get("videoModelId") != null ? Long.valueOf(body.get("videoModelId").toString()) : null;
        String imageModelCode = Objects.toString(body.get("imageModelCode"), null);
        String imagePrompt = Objects.toString(body.get("imagePrompt"), null);
        String aspectRatio = Objects.toString(body.get("aspectRatio"), null);
        String referenceImage = Objects.toString(body.get("referenceImage"), null);
        Long taskId = body.get("taskId") != null ? Long.valueOf(body.get("taskId").toString()) : null;
        String shotId = Objects.toString(body.get("shotId"), null);

        if (videoModelId == null) {
            throw new BusinessException(400, "视频模型ID不能为空");
        }
        if (imageModelCode == null || imageModelCode.isBlank()) {
            throw new BusinessException(400, "图片模型编码不能为空");
        }
        if (imagePrompt == null || imagePrompt.isBlank()) {
            throw new BusinessException(400, "生图提示词不能为空");
        }

        String imageUrl = videoAgentService.generateShotPreviewImage(videoModelId, imageModelCode, imagePrompt, aspectRatio, referenceImage);
        // 生图成功后回写到任务内容，便于任务历史展示图片
        if (taskId != null && shotId != null && !shotId.isBlank()) {
            try {
                videoAgentService.updateShotPreviewImage(taskId, shotId, imageUrl);
            } catch (Exception e) {
                // 回写失败不影响生图结果
            }
            // 创建图片子任务，与脚本任务建立父子关联
            try {
                Long subTaskId = genTaskService.createSubTask(userId, "video_agent", "video_agent_image",
                        "AI视频Agent", taskId, taskBrief("分镜预览图", shotId, imagePrompt), null);
                GenerateResult imgResult = new GenerateResult();
                imgResult.setImageUrls(Collections.singletonList(imageUrl));
                imgResult.setContent("分镜 " + shotId + " 预览图");
                genTaskService.markSuccess(subTaskId, imgResult);
            } catch (Exception e) {
                // 子任务创建失败不影响主流程
            }
        }
        Map<String, Object> result = new HashMap<>();
        result.put("imageUrl", imageUrl);
        return Result.success(result);
    }

    @Operation(summary = "生成单镜头视频", description = "根据分镜信息生成单个视频片段，失败自动重试最多3次")
    @PostMapping("/generate")
    @ExperienceQuota("video")
    public Result<Map<String, Object>> generateVideo(@RequestBody Map<String, Object> body) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }

        Long videoModelId = body.get("videoModelId") != null ? Long.valueOf(body.get("videoModelId").toString()) : null;
        String shotId = Objects.toString(body.get("shotId"), null);
        String prompt = Objects.toString(body.get("prompt"), null);
        Integer duration = body.get("duration") != null ? Integer.valueOf(body.get("duration").toString()) : null;
        String aspectRatio = Objects.toString(body.get("aspectRatio"), null);
        Long parentTaskId = body.get("taskId") != null ? Long.valueOf(body.get("taskId").toString()) : null;
        String quality = Objects.toString(body.get("quality"), null);
        Integer fps = body.get("fps") != null ? Integer.valueOf(body.get("fps").toString()) : null;
        String size = Objects.toString(body.get("size"), null);
        Boolean withAudio = body.get("withAudio") != null ? Boolean.valueOf(body.get("withAudio").toString()) : null;

        if (videoModelId == null) {
            throw new BusinessException(400, "视频模型ID不能为空");
        }
        if (shotId == null || shotId.isBlank()) {
            throw new BusinessException(400, "分镜ID不能为空");
        }
        if (prompt == null || prompt.isBlank()) {
            throw new BusinessException(400, "视频提示词不能为空");
        }

        SysLlmModel videoModel = sysLlmModelMapper.selectById(videoModelId);
        if (videoModel == null) {
            throw new BusinessException(400, "视频模型不存在");
        }

        // 优先按视频模型积分计费，未配置时回退到功能积分 video:agent
        membershipBenefitService.requireFeature(userId, "video:agent");
        int pointsCost = videoModel.getPointsCost() != null && videoModel.getPointsCost() > 0
                ? videoModel.getPointsCost()
                : featurePointsService.getCost("video:agent");
        if (pointsCost <= 0) {
            pointsCost = 120;
        }

        Integer balance = pointsService.getBalance(userId);
        if (balance < pointsCost) {
            throw new BusinessException(400, "积分不足，需要" + pointsCost + "积分");
        }

        String videoTaskId = videoAgentService.generateShotVideo(videoModelId, shotId, prompt, duration, aspectRatio,
                quality, fps, size, withAudio);

        pointsService.deduct(userId, pointsCost, null, "video:agent", "分镜: " + shotId, "video_agent");

        // 创建视频子任务，与脚本任务建立父子关联
        Long subTaskId = null;
        if (parentTaskId != null) {
            try {
                subTaskId = genTaskService.createSubTask(userId, "video_agent", "video_agent_video",
                        "AI视频Agent", parentTaskId, taskBrief("分镜视频", shotId, prompt), videoTaskId,
                        videoModel.getModelName() != null ? videoModel.getModelName() : videoModel.getCode());
            } catch (Exception e) {
                // 子任务创建失败不影响主流程
            }
        }

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", videoTaskId);
        result.put("subTaskId", subTaskId);
        result.put("pointsDeducted", pointsCost);
        return Result.success(result);
    }

    @Operation(summary = "查询视频任务状态", description = "查询第三方视频生成任务的真实状态，成功时返回视频地址")
    @GetMapping("/query-status")
    public Result<Map<String, Object>> queryStatus(@RequestParam String taskId) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        Map<String, Object> result = new HashMap<>();
        result.put("taskId", taskId);
        GenTask task = genTaskMapper.selectOne(new LambdaQueryWrapper<GenTask>()
                .eq(GenTask::getThirdPartyTaskId, taskId)
                .orderByDesc(GenTask::getId)
                .last("LIMIT 1"));
        if (task == null) {
            result.put("status", "pending");
            result.put("progress", 0);
            result.put("message", "任务尚未同步，请稍后查询");
            return Result.success(result);
        }
        if (!task.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权限访问该任务");
        }
        SysLlmModel videoModel = resolveVideoModel(task.getVideoModel());
        if (videoModel == null) {
            result.put("status", "pending");
            result.put("progress", 0);
            result.put("message", "无法识别视频模型，暂不能查询状态");
            return Result.success(result);
        }
        Map<String, Object> status = videoAgentService.queryVideoStatus(videoModel.getProvider(), taskId,
                videoModel.getModelName() != null ? videoModel.getModelName() : videoModel.getCode());
        result.putAll(status);
        return Result.success(result);
    }

    /** 任务历史展示用：类型 + 镜头 + 内容摘要，避免只看到分镜编号 */
    private String taskBrief(String label, String shotId, String detail) {
        String head = label + "（" + (shotId == null ? "-" : shotId) + "）";
        if (detail == null || detail.isBlank()) {
            return head;
        }
        String text = detail.replaceAll("\\s+", " ").trim();
        if (text.length() > 120) {
            text = text.substring(0, 120) + "…";
        }
        return head + "：" + text;
    }

    private SysLlmModel resolveVideoModel(String videoModel) {
        if (videoModel == null || videoModel.isBlank()) {
            return null;
        }
        return sysLlmModelMapper.selectOne(new LambdaQueryWrapper<SysLlmModel>()
                .and(w -> w.eq(SysLlmModel::getModelName, videoModel).or().eq(SysLlmModel::getCode, videoModel))
                .last("LIMIT 1"));
    }
}
