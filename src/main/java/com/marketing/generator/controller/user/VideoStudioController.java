package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.security.ExperienceQuota;
import com.marketing.generator.service.ProductImageService;
import com.marketing.generator.service.VideoStudioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI短视频工作室接口：项目化四步流程 + 状态轮询 + 合成。
 */
@Tag(name = "AI短视频工作室")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/video/studio")
public class VideoStudioController {

    private final VideoStudioService videoStudioService;
    private final ProductImageService productImageService;

    public VideoStudioController(VideoStudioService videoStudioService, ProductImageService productImageService) {
        this.videoStudioService = videoStudioService;
        this.productImageService = productImageService;
    }

    @Operation(summary = "上传商品图（dataURL，返回 /files 地址）")
    @PostMapping("/product-images")
    public Result<Map<String, Object>> uploadProductImage(@RequestBody Map<String, Object> body) {
        Object dataUrl = body.get("dataUrl");
        String url = productImageService.store(currentUserId(), dataUrl == null ? null : String.valueOf(dataUrl));
        return Result.success(Map.of("url", url));
    }

    @Operation(summary = "创建短视频项目")
    @PostMapping("/projects")
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        return Result.success(videoStudioService.createProject(currentUserId(), body));
    }

    @Operation(summary = "我的短视频项目列表")
    @GetMapping("/projects")
    public Result<List<Map<String, Object>>> list() {
        return Result.success(videoStudioService.listProjects(currentUserId()));
    }

    @Operation(summary = "项目详情（含分镜/合成任务/积分）")
    @GetMapping("/projects/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(videoStudioService.detail(currentUserId(), id));
    }

    @Operation(summary = "更新项目基础配置")
    @PutMapping("/projects/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return Result.success(videoStudioService.updateProject(currentUserId(), id, body));
    }

    @Operation(summary = "提交分镜脚本生成任务（后台生成，前端轮询状态）")
    @PostMapping("/projects/{id}/script")
    @ExperienceQuota("text")
    public Result<Map<String, Object>> generateScript(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(videoStudioService.startScriptGeneration(currentUserId(), id, body == null ? Map.of() : body));
    }

    @Operation(summary = "保存编辑后的分镜")
    @PutMapping("/projects/{id}/shots")
    @SuppressWarnings("unchecked")
    public Result<Map<String, Object>> saveShots(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object raw = body.get("shots");
        if (!(raw instanceof List)) {
            throw new BusinessException(400, "shots不能为空");
        }
        List<Map<String, Object>> shots = new ArrayList<>();
        for (Object item : (List<Object>) raw) {
            if (item instanceof Map) {
                shots.add((Map<String, Object>) item);
            }
        }
        return Result.success(videoStudioService.saveShots(currentUserId(), id, shots));
    }

    @Operation(summary = "生成单镜关键帧（首帧图）")
    @PostMapping("/projects/{id}/shots/{shotId}/image")
    @ExperienceQuota("image")
    public Result<Map<String, Object>> generateFrame(@PathVariable Long id, @PathVariable Long shotId,
                                                     @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(videoStudioService.generateFrame(currentUserId(), id, shotId,
                body == null ? Map.of() : body));
    }

    @Operation(summary = "提交单镜视频（首帧图生视频）")
    @PostMapping("/projects/{id}/shots/{shotId}/video")
    @ExperienceQuota("video")
    public Result<Map<String, Object>> submitVideo(@PathVariable Long id, @PathVariable Long shotId,
                                                    @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(videoStudioService.submitShotVideo(currentUserId(), id, shotId,
                body == null ? Map.of() : body));
    }

    @Operation(summary = "重试单镜视频（失败退款后重新提交）")
    @PostMapping("/projects/{id}/shots/{shotId}/retry")
    @ExperienceQuota("video")
    public Result<Map<String, Object>> retryVideo(@PathVariable Long id, @PathVariable Long shotId,
                                                  @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(videoStudioService.retryShotVideo(currentUserId(), id, shotId,
                body == null ? Map.of() : body));
    }

    @Operation(summary = "轮询项目状态（内部节流查询第三方）")
    @GetMapping("/projects/{id}/status")
    public Result<Map<String, Object>> status(@PathVariable Long id) {
        return Result.success(videoStudioService.refreshProjectStatus(currentUserId(), id));
    }

    @Operation(summary = "合成成片（ffmpeg）")
    @PostMapping("/projects/{id}/compose")
    public Result<Map<String, Object>> compose(@PathVariable Long id,
                                               @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(videoStudioService.compose(currentUserId(), id, body == null ? Map.of() : body));
    }

    @Operation(summary = "获取成片分享信息")
    @GetMapping("/projects/{id}/share")
    public Result<Map<String, Object>> share(@PathVariable Long id) {
        return Result.success(videoStudioService.share(currentUserId(), id));
    }

    @Operation(summary = "删除短视频项目")
    @DeleteMapping("/projects/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        videoStudioService.deleteProject(currentUserId(), id);
        return Result.success();
    }

    private Long currentUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }
}
