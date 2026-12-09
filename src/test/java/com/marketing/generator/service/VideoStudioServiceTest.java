package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.entity.VideoProject;
import com.marketing.generator.entity.VideoShot;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.VideoProjectMapper;
import com.marketing.generator.mapper.VideoRenderJobMapper;
import com.marketing.generator.mapper.VideoShotMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 短视频工作室核心编排测试：首帧图生视频透传、扣费、失败退款、状态流转。
 */
class VideoStudioServiceTest {

    private VideoProjectMapper projectMapper;
    private VideoShotMapper shotMapper;
    private VideoRenderJobMapper renderJobMapper;
    private SysLlmModelMapper modelMapper;
    private VideoAgentService videoAgentService;
    private VideoComposeService composeService;
    private VideoStorageService storageService;
    private PointsService pointsService;
    private FeaturePointsService featurePointsService;
    private MembershipBenefitService membershipBenefitService;
    private GenTaskService genTaskService;
    private VideoScriptGenerationService scriptGenerationService;
    private VideoStudioService service;

    private VideoProject project;
    private VideoShot shot;
    private SysLlmModel videoModel;

    @BeforeEach
    void setUp() {
        projectMapper = mock(VideoProjectMapper.class);
        shotMapper = mock(VideoShotMapper.class);
        renderJobMapper = mock(VideoRenderJobMapper.class);
        modelMapper = mock(SysLlmModelMapper.class);
        videoAgentService = mock(VideoAgentService.class);
        composeService = mock(VideoComposeService.class);
        storageService = mock(VideoStorageService.class);
        pointsService = mock(PointsService.class);
        featurePointsService = mock(FeaturePointsService.class);
        membershipBenefitService = mock(MembershipBenefitService.class);
        genTaskService = mock(GenTaskService.class);
        scriptGenerationService = mock(VideoScriptGenerationService.class);
        service = new VideoStudioService(projectMapper, shotMapper, renderJobMapper, modelMapper,
                videoAgentService, composeService, storageService, pointsService,
                featurePointsService, membershipBenefitService, genTaskService,
                scriptGenerationService);

        project = new VideoProject();
        project.setId(1L);
        project.setUserId(9L);
        project.setStatus("FRAMES_READY");
        project.setAspectRatio("9:16");
        project.setTotalDuration(5);
        project.setVideoModelId(2L);
        project.setConfigJson(JSONUtil.toJsonStr(Map.of("quality", "speed", "size", "1080x1920", "fps", 30)));
        project.setConsumedPoints(0);

        shot = new VideoShot();
        shot.setId(5L);
        shot.setProjectId(1L);
        shot.setUserId(9L);
        shot.setShotKey("shot_001");
        shot.setShotNo(1);
        shot.setDuration(5);
        shot.setImageUrl("/files/images/20261120/a.png");
        shot.setImagePrompt("a cat");
        shot.setStatus("IMAGE_READY");
        shot.setPointsCost(0);

        videoModel = new SysLlmModel();
        videoModel.setId(2L);
        videoModel.setCode("cogvideo");
        videoModel.setName("CogVideoX-3");
        videoModel.setModelName("cogvideox-3");
        videoModel.setProvider("zhipu_video");
        videoModel.setModelType("video");
        videoModel.setVideoDuration(5);
        videoModel.setVideoI2vSupported(1);

        when(projectMapper.selectById(anyLong())).thenReturn(project);
        when(shotMapper.selectById(5L)).thenReturn(shot);
        when(shotMapper.selectList(any(Wrapper.class))).thenReturn(List.of(shot));
        when(modelMapper.selectById(2L)).thenReturn(videoModel);
        when(pointsService.getBalance(anyLong())).thenReturn(1000);
        when(storageService.toInlineImage(anyString())).thenReturn("data:image/jpeg;base64,QUJD");
        when(featurePointsService.getCost("video:agent")).thenReturn(30);
        when(featurePointsService.getCost("image:generate")).thenReturn(5);
        when(featurePointsService.getCost("video:script")).thenReturn(5);
        when(featurePointsService.getCost("video:compose")).thenReturn(15);
    }

    @Test
    void generateFrame_whenImageFailed_marksShotFailedAndRefreshesProject() {
        VideoShot target = new VideoShot();
        target.setId(6L);
        target.setProjectId(1L);
        target.setShotNo(2);
        target.setShotKey("shot_002");
        target.setStatus("PENDING");
        target.setImagePrompt("a dog");
        when(shotMapper.selectById(6L)).thenReturn(target);

        VideoShot shotOne = new VideoShot();
        shotOne.setId(5L);
        shotOne.setImageUrl("/files/images/20261120/a.png");
        shotOne.setStatus("IMAGE_READY");
        VideoShot shotTwo = new VideoShot();
        shotTwo.setId(6L);
        shotTwo.setStatus("FAILED");
        when(shotMapper.selectList(any(Wrapper.class))).thenReturn(List.of(shotOne, shotTwo));

        when(videoAgentService.generateShotPreviewImage(anyLong(), eq("glm-image"), anyString(),
                anyString(), nullable(String.class)))
                .thenThrow(new BusinessException(500, "智谱图片API鉴权失败"));

        assertThrows(BusinessException.class,
                () -> service.generateFrame(9L, 1L, 6L, Map.of("imageModelCode", "glm-image")));

        ArgumentCaptor<VideoShot> shotCaptor = ArgumentCaptor.forClass(VideoShot.class);
        verify(shotMapper, atLeastOnce()).updateById(shotCaptor.capture());
        assertTrue(shotCaptor.getAllValues().stream().anyMatch(s -> "FAILED".equals(s.getStatus())),
                "失败镜头应标记 FAILED，便于前端展示原因并重试");

        ArgumentCaptor<VideoProject> projectCaptor = ArgumentCaptor.forClass(VideoProject.class);
        verify(projectMapper, atLeastOnce()).updateById(projectCaptor.capture());
        assertTrue(projectCaptor.getAllValues().stream().anyMatch(p -> "PARTIAL_FAILED".equals(p.getStatus())),
                "失败后项目应刷新为 PARTIAL_FAILED，避免停留在 FRAME_GENERATING");
    }

    @Test
    void updateProject_whenVideoRunning_rejectsModelSwitch() {
        when(shotMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service.updateProject(9L, 1L, Map.of("videoModelId", 99L)));

        assertTrue(e.getMessage().contains("正在生成视频"));
    }

    @Test
    void updateProject_whenProductImagesExceedLimit_rejects() {
        when(storageService.isProductImageUrl(anyString())).thenReturn(true);

        BusinessException e = assertThrows(BusinessException.class, () -> service.updateProject(9L, 1L,
                Map.of("productImages", List.of(
                        "/files/products/9/20261121/a.jpg",
                        "/files/products/9/20261121/b.jpg",
                        "/files/products/9/20261121/c.jpg",
                        "/files/products/9/20261121/d.jpg"))));

        assertTrue(e.getMessage().contains("最多上传3张"));
    }

    @Test
    void generateFrame_productShot_usesSelectedProductReference() {
        String productImage = "/files/products/9/20261121/main.jpg";
        project.setProductImagesJson(JSONUtil.toJsonStr(List.of(productImage)));
        shot.setProductFocus(1);
        shot.setProductRefImage(productImage);
        when(videoAgentService.generateShotPreviewImage(eq(2L), eq("glm-image"), anyString(),
                eq("9:16"), eq(productImage))).thenReturn("https://cdn/p.jpg");
        when(storageService.downloadImage(anyLong(), eq("https://cdn/p.jpg")))
                .thenReturn("/files/images/20261121/p.png");

        service.generateFrame(9L, 1L, 5L, Map.of("imageModelCode", "glm-image"));

        verify(videoAgentService).generateShotPreviewImage(eq(2L), eq("glm-image"), anyString(),
                eq("9:16"), eq(productImage));
    }

    @Test
    void generateFrame_productShot_switchesUnsupportedModelToReferenceCapable() {
        String productImage = "/files/products/9/20261121/main.jpg";
        project.setProductImagesJson(JSONUtil.toJsonStr(List.of(productImage)));
        shot.setProductFocus(1);
        shot.setProductRefImage(productImage);

        SysLlmModel zhipuImage = new SysLlmModel();
        zhipuImage.setCode("glm-image");
        zhipuImage.setProvider("zhipu_video");
        zhipuImage.setModelType("image");
        zhipuImage.setEnabled(1);
        SysLlmModel minimaxImage = new SysLlmModel();
        minimaxImage.setCode("minimax-image-01");
        minimaxImage.setProvider("minimax_image");
        minimaxImage.setModelType("image");
        minimaxImage.setEnabled(1);
        when(modelMapper.selectOne(any(Wrapper.class))).thenReturn(zhipuImage, minimaxImage);

        service.generateFrame(9L, 1L, 5L, Map.of("imageModelCode", "glm-image"));

        verify(videoAgentService).generateShotPreviewImage(eq(2L), eq("minimax-image-01"), anyString(),
                eq("9:16"), eq(productImage));
    }

    @Test
    void submitShotVideo_productFirstFrame_allowsNoKeyframe() {
        String productImage = "/files/products/9/20261121/main.jpg";
        project.setProductImagesJson(JSONUtil.toJsonStr(List.of(productImage)));
        shot.setImageUrl(null);
        shot.setProductFocus(1);
        shot.setProductFirstFrame(1);
        when(storageService.toInlineImage(eq(productImage), eq("9:16")))
                .thenReturn("data:image/jpeg;base64,UFJPRFVDVA==");
        when(videoAgentService.generateShotVideo(eq(2L), eq("shot_001"), anyString(), eq(5), eq("9:16"),
                anyString(), anyInt(), anyString(), any(Boolean.class),
                eq("data:image/jpeg;base64,UFJPRFVDVA=="))).thenReturn("tp-product");

        service.submitShotVideo(9L, 1L, 5L, Map.of());

        verify(videoAgentService).generateShotVideo(eq(2L), eq("shot_001"), anyString(), eq(5), eq("9:16"),
                anyString(), anyInt(), anyString(), any(Boolean.class),
                eq("data:image/jpeg;base64,UFJPRFVDVA=="));
    }

    @Test
    void submitShotVideo_passesFirstFrameAndDeducts() {
        when(videoAgentService.generateShotVideo(eq(2L), eq("shot_001"), anyString(), eq(5), eq("9:16"),
                anyString(), anyInt(), anyString(), any(Boolean.class), eq("data:image/jpeg;base64,QUJD")))
                .thenReturn("tp-123");
        when(genTaskService.createSubTask(anyLong(), anyString(), anyString(), anyString(),
                isNull(), anyString(), eq("tp-123"), anyString())).thenReturn(77L);

        Map<String, Object> result = service.submitShotVideo(9L, 1L, 5L, Map.of());

        assertNotNull(result);
        verify(videoAgentService).generateShotVideo(eq(2L), eq("shot_001"), anyString(), eq(5), eq("9:16"),
                anyString(), anyInt(), anyString(), any(Boolean.class), eq("data:image/jpeg;base64,QUJD"));
        verify(pointsService).deduct(eq(9L), eq(30), isNull(), eq("video:agent"), anyString(), eq("video_studio"));

        ArgumentCaptor<VideoShot> captor = ArgumentCaptor.forClass(VideoShot.class);
        verify(shotMapper, atLeastOnce()).updateById(captor.capture());
        VideoShot submitted = captor.getAllValues().stream()
                .filter(s -> "VIDEO_GENERATING".equals(s.getStatus()))
                .findFirst().orElse(null);
        assertNotNull(submitted, "提交后应更新为 VIDEO_GENERATING");
        assertEquals("tp-123", submitted.getThirdPartyTaskId());
        assertEquals(77L, submitted.getGenTaskId());
        assertEquals(30, submitted.getPointsCost());
    }

    @Test
    void submitShotVideo_usesVideoModelPoints() {
        videoModel.setPointsCost(150);
        when(videoAgentService.generateShotVideo(eq(2L), eq("shot_001"), anyString(), eq(5), eq("9:16"),
                anyString(), anyInt(), anyString(), any(Boolean.class), eq("data:image/jpeg;base64,QUJD")))
                .thenReturn("tp-model-points");

        service.submitShotVideo(9L, 1L, 5L, Map.of());

        verify(pointsService).deduct(eq(9L), eq(150), isNull(), eq("video:agent"), anyString(), eq("video_studio"));
    }

    @Test
    void refreshStatus_whenThirdPartyFailed_refundsPoints() {
        project.setStatus("SHOT_GENERATING");
        shot.setStatus("VIDEO_GENERATING");
        shot.setThirdPartyTaskId("tp-err");
        shot.setPointsCost(30);
        when(videoAgentService.queryVideoStatus("zhipu_video", "tp-err", "cogvideox-3"))
                .thenReturn(Map.of("status", "failed", "message", "内容审核未通过"));

        service.refreshProjectStatus(9L, 1L);

        verify(pointsService).recharge(eq(9L), eq(30), anyString(), isNull(), eq("video_studio"));
        ArgumentCaptor<VideoShot> captor = ArgumentCaptor.forClass(VideoShot.class);
        verify(shotMapper, atLeastOnce()).updateById(captor.capture());
        VideoShot failed = captor.getAllValues().stream()
                .filter(s -> "FAILED".equals(s.getStatus()))
                .findFirst().orElse(null);
        assertNotNull(failed, "第三方失败应标记 FAILED");
        boolean refunded = captor.getAllValues().stream()
                .anyMatch(s -> s.getPointsCost() != null && s.getPointsCost() == 0);
        org.junit.jupiter.api.Assertions.assertTrue(refunded, "退款后应将分镜已扣积分清零");
    }

    @Test
    void refreshStatus_whenSuccess_downloadsVideoToLocal() {
        project.setStatus("SHOT_GENERATING");
        shot.setStatus("VIDEO_GENERATING");
        shot.setThirdPartyTaskId("tp-ok");
        shot.setPointsCost(30);
        when(videoAgentService.queryVideoStatus("zhipu_video", "tp-ok", "cogvideox-3"))
                .thenReturn(Map.of("status", "success", "videoUrl", "https://cdn/v.mp4",
                        "coverUrl", "https://cdn/c.jpg"));
        when(storageService.downloadVideo(eq(5L), eq("https://cdn/v.mp4"))).thenReturn("/files/videos/20261120/v.mp4");
        when(storageService.downloadCover(eq(5L), eq("https://cdn/c.jpg"))).thenReturn("/files/video-covers/20261120/c.jpg");

        service.refreshProjectStatus(9L, 1L);

        verify(storageService).downloadVideo(5L, "https://cdn/v.mp4");
        ArgumentCaptor<VideoShot> captor = ArgumentCaptor.forClass(VideoShot.class);
        verify(shotMapper, atLeastOnce()).updateById(captor.capture());
        VideoShot ready = captor.getAllValues().stream()
                .filter(s -> "VIDEO_READY".equals(s.getStatus()))
                .findFirst().orElse(null);
        assertNotNull(ready);
        assertEquals("/files/videos/20261120/v.mp4", ready.getVideoUrl());
    }
}
