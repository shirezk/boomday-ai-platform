package com.marketing.generator.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 分镜脚本后台生成：让提交接口快速返回，前端通过项目状态轮询展示进度与结果。
 */
@Service
public class VideoScriptGenerationService {

    private static final Logger log = LoggerFactory.getLogger(VideoScriptGenerationService.class);

    private final VideoStudioService videoStudioService;

    public VideoScriptGenerationService(VideoStudioService videoStudioService) {
        this.videoStudioService = videoStudioService;
    }

    @Async("videoTaskExecutor")
    public void generate(Long userId, Long projectId, Map<String, Object> body) {
        try {
            videoStudioService.runScriptGeneration(userId, projectId, body);
        } catch (Exception e) {
            log.error("分镜脚本后台生成失败 projectId={}: {}", projectId, e.getMessage(), e);
            videoStudioService.markScriptFailed(projectId, e.getMessage());
        }
    }
}
