package com.marketing.generator.service;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.entity.VideoProject;
import com.marketing.generator.entity.VideoRenderJob;
import com.marketing.generator.entity.VideoShot;
import com.marketing.generator.mapper.VideoProjectMapper;
import com.marketing.generator.mapper.VideoRenderJobMapper;
import com.marketing.generator.mapper.VideoShotMapper;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 合成链路功能测试：真实调用 ffmpeg，验证规范化 → 拼接 → 字幕 → 封面 → 导出。
 * 本机未安装 ffmpeg 时自动跳过。
 */
class VideoComposeServiceTest {

    @TempDir
    Path uploadDir;

    private VideoProjectMapper projectMapper;
    private VideoShotMapper shotMapper;
    private VideoRenderJobMapper renderJobMapper;
    private VideoComposeService service;

    @BeforeAll
    static void checkFfmpeg() {
        Assumptions.assumeTrue(commandAvailable("ffmpeg"), "本机未安装 ffmpeg，跳过合成功能测试");
    }

    @BeforeEach
    void setUp() {
        projectMapper = mock(VideoProjectMapper.class);
        shotMapper = mock(VideoShotMapper.class);
        renderJobMapper = mock(VideoRenderJobMapper.class);
        StorageProperties props = new StorageProperties();
        props.setUploadDir(uploadDir.toString());
        props.setAccessPrefix("/files");
        service = new VideoComposeService(props, projectMapper, shotMapper, renderJobMapper);
        ReflectionTestUtils.setField(service, "ffmpegPath", "ffmpeg");
        ReflectionTestUtils.setField(service, "fontName", "Microsoft YaHei");
    }

    @Test
    void compose_producesMp4AndCover() throws Exception {
        Path srcDir = uploadDir.resolve("test-src");
        Files.createDirectories(srcDir);
        createClip(srcDir.resolve("clip1.mp4"));
        createClip(srcDir.resolve("clip2.mp4"));

        VideoProject project = new VideoProject();
        project.setId(1L);
        project.setUserId(9L);
        project.setTitle("合成测试");
        project.setAspectRatio("9:16");
        project.setTotalDuration(4);

        VideoShot shot1 = shot(11L, 1, 2, "/files/test-src/clip1.mp4", "第一镜字幕");
        VideoShot shot2 = shot(12L, 2, 2, "/files/test-src/clip2.mp4", "第二镜字幕");

        VideoRenderJob job = new VideoRenderJob();
        job.setId(1L);
        job.setProjectId(1L);
        job.setUserId(9L);
        job.setConfigJson(JSONUtil.toJsonStr(java.util.Map.of(
                "subtitles", true,
                "bgm", "off",
                "transition", "fade",
                "cover", true)));

        when(renderJobMapper.selectById(1L)).thenReturn(job);
        when(projectMapper.selectById(1L)).thenReturn(project);
        when(shotMapper.selectList(any(Wrapper.class))).thenReturn(List.of(shot1, shot2));

        service.composeAsync(1L);

        ArgumentCaptor<VideoRenderJob> captor = ArgumentCaptor.forClass(VideoRenderJob.class);
        verify(renderJobMapper, atLeastOnce()).updateById(captor.capture());
        VideoRenderJob success = captor.getAllValues().stream()
                .filter(j -> "SUCCESS".equals(j.getStatus()))
                .findFirst().orElse(null);
        String lastError = captor.getAllValues().stream()
                .map(VideoRenderJob::getErrorMsg)
                .filter(java.util.Objects::nonNull)
                .reduce((a, b) -> b)
                .orElse("无");
        assertNotNull(success, "合成应成功，失败信息: " + lastError);
        assertTrue(success.getOutputUrl().startsWith("/files/video-projects/"), success.getOutputUrl());
        assertNotNull(success.getCoverUrl());

        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Path output = Paths.get(uploadDir.toString(), "video-projects", date, "project_1_1.mp4");
        Path cover = Paths.get(uploadDir.toString(), "video-projects", date, "project_1_1.jpg");
        assertTrue(Files.exists(output), "成片应存在: " + output);
        assertTrue(Files.size(output) > 1000, "成片文件不应为空");
        assertTrue(Files.exists(cover), "封面应存在: " + cover);
        assertTrue(success.getFileSize() != null && success.getFileSize() > 0);
    }

    private VideoShot shot(Long id, int no, int duration, String url, String subtitle) {
        VideoShot shot = new VideoShot();
        shot.setId(id);
        shot.setProjectId(1L);
        shot.setShotNo(no);
        shot.setDuration(duration);
        shot.setVideoUrl(url);
        shot.setSubtitle(subtitle);
        shot.setStatus("VIDEO_READY");
        return shot;
    }

    private void createClip(Path target) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(
                "ffmpeg", "-y",
                "-f", "lavfi",
                "-i", "color=c=0x3355ff:s=540x960:d=2:r=30",
                "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p",
                target.toAbsolutePath().toString()
        );
        builder.redirectErrorStream(true);
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process process = builder.start();
        boolean finished = process.waitFor(2, TimeUnit.MINUTES);
        assertTrue(finished && process.exitValue() == 0, "生成测试素材失败");
        assertTrue(Files.exists(target) && Files.size(target) > 0);
    }

    private static boolean commandAvailable(String command) {
        try {
            Process process = new ProcessBuilder(command, "-version")
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            if (finished) {
                process.destroyForcibly();
            }
            return finished && process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
