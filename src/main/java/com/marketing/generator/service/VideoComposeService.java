package com.marketing.generator.service;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.entity.VideoProject;
import com.marketing.generator.entity.VideoRenderJob;
import com.marketing.generator.entity.VideoShot;
import com.marketing.generator.mapper.VideoProjectMapper;
import com.marketing.generator.mapper.VideoRenderJobMapper;
import com.marketing.generator.mapper.VideoShotMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 短视频合成服务（ffmpeg v1）：
 * 规范化分辨率/帧率 → 拼接（可选淡入淡出）→ 烧录字幕 → 混入BGM → 导出封面。
 */
@Service
public class VideoComposeService {

    private static final Logger log = LoggerFactory.getLogger(VideoComposeService.class);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int PROCESS_TIMEOUT_MINUTES = 15;
    private static final List<String> FFMPEG_CANDIDATES = List.of(
            "/usr/bin/ffmpeg",
            "/usr/local/bin/ffmpeg",
            "/opt/ffmpeg/ffmpeg",
            "/snap/bin/ffmpeg",
            "./ffmpeg",
            "./tools/ffmpeg/ffmpeg"
    );

    private final StorageProperties storageProperties;
    private final VideoProjectMapper projectMapper;
    private final VideoShotMapper shotMapper;
    private final VideoRenderJobMapper renderJobMapper;

    @Value("${app.video.ffmpeg-path:ffmpeg}")
    private String ffmpegPath;

    @Value("${app.video.font-name:Microsoft YaHei}")
    private String fontName;

    private volatile String resolvedFfmpegPath;

    public VideoComposeService(StorageProperties storageProperties,
                               VideoProjectMapper projectMapper,
                               VideoShotMapper shotMapper,
                               VideoRenderJobMapper renderJobMapper) {
        this.storageProperties = storageProperties;
        this.projectMapper = projectMapper;
        this.shotMapper = shotMapper;
        this.renderJobMapper = renderJobMapper;
    }

    @Async("videoTaskExecutor")
    public void composeAsync(Long jobId) {
        VideoRenderJob job = renderJobMapper.selectById(jobId);
        if (job == null) {
            log.warn("合成任务不存在: {}", jobId);
            return;
        }
        VideoProject project = projectMapper.selectById(job.getProjectId());
        if (project == null) {
            fail(job, null, "项目不存在");
            return;
        }
        Path tempDir = null;
        try {
            mark(job, project, "RUNNING", "PREPARE", 5);
            List<VideoShot> shots = shotMapper.selectList(new LambdaQueryWrapper<VideoShot>()
                    .eq(VideoShot::getProjectId, project.getId())
                    .orderByAsc(VideoShot::getShotNo));
            if (shots == null || shots.isEmpty()) {
                throw new IllegalStateException("没有可合成的分镜");
            }
            for (VideoShot shot : shots) {
                if (shot.getVideoUrl() == null || shot.getVideoUrl().isBlank()) {
                    throw new IllegalStateException("分镜 " + shot.getShotNo() + " 还没有生成视频");
                }
            }

            String date = LocalDate.now().format(DATE_FMT);
            Path outputDir = Paths.get(storageProperties.getUploadDir(), "video-projects", date);
            Files.createDirectories(outputDir);
            tempDir = outputDir.resolve("job_" + jobId);
            Files.createDirectories(tempDir);

            mark(job, project, "RUNNING", "NORMALIZE", 15);
            JSONObject config = parseConfig(job.getConfigJson());
            String transition = config.getStr("transition", "fade");
            List<String> clips = new ArrayList<>();
            int width = resolveWidth(project.getAspectRatio());
            int height = resolveHeight(project.getAspectRatio());
            for (int i = 0; i < shots.size(); i++) {
                VideoShot shot = shots.get(i);
                Path source = materialize(shot.getVideoUrl(), tempDir, "src_" + (i + 1) + ".mp4");
                String clipName = "clip_" + (i + 1) + ".mp4";
                normalize(source, tempDir.resolve(clipName), width, height, Math.max(1, shot.getDuration()),
                        !"none".equalsIgnoreCase(transition));
                clips.add(clipName);
                mark(job, project, "RUNNING", "NORMALIZE", 15 + (int) (20.0 * (i + 1) / shots.size()));
            }

            mark(job, project, "RUNNING", "CONCAT", 40);
            String merged = "merged.mp4";
            concat(clips, tempDir, merged);

            String withSubtitles = "subtitled.mp4";
            boolean subtitlesOk = false;
            if (config.getBool("subtitles", true)) {
                mark(job, project, "RUNNING", "SUBTITLE", 55);
                try {
                    Path ass = writeAss(shots, tempDir);
                    burnSubtitles(merged, ass, withSubtitles, tempDir);
                    subtitlesOk = true;
                } catch (Exception e) {
                    log.warn("字幕烧录失败，降级为无字幕成片: {}", e.getMessage());
                }
            }

            mark(job, project, "RUNNING", "AUDIO", 70);
            String audioInput = subtitlesOk ? withSubtitles : merged;
            String finalName = "project_" + project.getId() + "_" + jobId + ".mp4";
            Path finalFile = outputDir.resolve(finalName);
            boolean bgmOk = applyBgm(audioInput, finalFile, tempDir, config);

            mark(job, project, "RUNNING", "EXPORT", 85);
            if (config.getBool("cover", true)) {
                Path cover = outputDir.resolve("project_" + project.getId() + "_" + jobId + ".jpg");
                try {
                    extractCover(finalFile, cover, tempDir);
                } catch (Exception e) {
                    log.warn("封面导出失败: {}", e.getMessage());
                }
            }

            String relPath = "/video-projects/" + date + "/" + finalName;
            String outputUrl = storageProperties.getAccessPrefix() + relPath;
            String coverUrl = storageProperties.getAccessPrefix() + "/video-projects/" + date
                    + "/project_" + project.getId() + "_" + jobId + ".jpg";
            Path coverFile = outputDir.resolve("project_" + project.getId() + "_" + jobId + ".jpg");
            if (!Files.exists(coverFile)) {
                coverUrl = null;
            }

            VideoRenderJob update = new VideoRenderJob();
            update.setId(job.getId());
            update.setStatus("SUCCESS");
            update.setStage("DONE");
            update.setProgress(100);
            update.setOutputUrl(outputUrl);
            update.setCoverUrl(coverUrl);
            update.setFileSize(Files.exists(finalFile) ? Files.size(finalFile) : null);
            update.setDuration(shots.stream().mapToInt(s -> s.getDuration() == null ? 0 : s.getDuration()).sum());
            update.setFinishedAt(LocalDateTime.now());
            renderJobMapper.updateById(update);

            VideoProject projectUpdate = new VideoProject();
            projectUpdate.setId(project.getId());
            projectUpdate.setStatus("SUCCESS");
            projectUpdate.setProgress(100);
            projectUpdate.setFinalVideoUrl(outputUrl);
            projectUpdate.setCoverUrl(coverUrl);
            projectUpdate.setErrorMsg(null);
            projectMapper.updateById(projectUpdate);

            log.info("短视频合成完成: projectId={}, jobId={}, url={}, bgm={}, subtitles={}",
                    project.getId(), jobId, outputUrl, bgmOk, subtitlesOk);
        } catch (Exception e) {
            log.error("短视频合成失败: jobId={}", jobId, e);
            fail(job, project, e.getMessage());
        } finally {
            if (tempDir != null) {
                cleanup(tempDir);
            }
        }
    }

    public boolean isFfmpegAvailable() {
        return resolveFfmpegPath() != null;
    }

    /**
     * 解析可用的 ffmpeg 路径：优先使用配置值，默认路径会额外探测常见安装位置，
     * 兼容 Docker 镜像、源码部署与 Windows 本地开发。
     */
    private String resolveFfmpegPath() {
        if (resolvedFfmpegPath != null) {
            return resolvedFfmpegPath;
        }
        String configured = ffmpegPath == null || ffmpegPath.isBlank() ? "ffmpeg" : ffmpegPath.trim();
        List<String> candidates = new ArrayList<>();
        candidates.add(configured);
        if ("ffmpeg".equals(configured)) {
            candidates.addAll(FFMPEG_CANDIDATES);
        }
        for (String candidate : candidates) {
            if (probe(candidate)) {
                resolvedFfmpegPath = candidate;
                log.info("ffmpeg可用: {}", candidate);
                return candidate;
            }
        }
        log.error("ffmpeg不可用: 已尝试 {}，请安装 ffmpeg 或设置环境变量 FFMPEG_PATH", candidates);
        return null;
    }

    private boolean probe(String path) {
        try {
            Process process = new ProcessBuilder(path, "-version").redirectErrorStream(true).start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String ffmpeg() {
        String path = resolveFfmpegPath();
        if (path == null) {
            throw new IllegalStateException("ffmpeg不可用，请安装 ffmpeg 或通过 FFMPEG_PATH 指定可执行文件路径");
        }
        return path;
    }

    private void normalize(Path source, Path target, int width, int height, int duration, boolean fade) throws Exception {
        String vf = "scale=" + width + ":" + height + ":force_original_aspect_ratio=decrease,"
                + "pad=" + width + ":" + height + ":(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30";
        if (fade && duration > 1) {
            double outStart = Math.max(0, duration - 0.25);
            vf += ",fade=t=in:st=0:d=0.25,fade=t=out:st=" + String.format(Locale.ROOT, "%.2f", outStart) + ":d=0.25";
        }
        List<String> cmd = List.of(
                ffmpeg(), "-y",
                "-i", source.getFileName().toString(),
                "-t", String.valueOf(duration),
                "-vf", vf,
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                "-pix_fmt", "yuv420p", "-an",
                target.getFileName().toString()
        );
        run(cmd, target.getParent());
    }

    private void concat(List<String> clips, Path dir, String output) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (String clip : clips) {
            sb.append("file '").append(clip).append("'\n");
        }
        Files.writeString(dir.resolve("concat.txt"), sb.toString(), StandardCharsets.UTF_8);
        run(List.of(ffmpeg(), "-y", "-f", "concat", "-safe", "0", "-i", "concat.txt",
                "-c", "copy", output), dir);
    }

    private Path writeAss(List<VideoShot> shots, Path dir) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("[Script Info]\n");
        sb.append("ScriptType: v4.00+\n");
        sb.append("PlayResX: 1080\n");
        sb.append("PlayResY: 1920\n");
        sb.append("WrapStyle: 2\n");
        sb.append("ScaledBorderAndShadow: yes\n\n");
        sb.append("[V4+ Styles]\n");
        sb.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n");
        sb.append("Style: Default,").append(fontName)
                .append(",54,&H00FFFFFF,&H000000FF,&H00000000,&H64000000,-1,0,0,0,100,100,0,0,1,3,1,2,60,60,120,1\n\n");
        sb.append("[Events]\n");
        sb.append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n");
        double cursor = 0;
        for (VideoShot shot : shots) {
            int dur = shot.getDuration() == null ? 0 : shot.getDuration();
            if (dur <= 0) {
                continue;
            }
            String text = shot.getSubtitle() != null && !shot.getSubtitle().isBlank()
                    ? shot.getSubtitle() : shot.getNarration();
            if (text != null && !text.isBlank()) {
                sb.append("Dialogue: 0,").append(formatAssTime(cursor)).append(",")
                        .append(formatAssTime(cursor + dur)).append(",Default,,0,0,0,,")
                        .append(escapeAss(text)).append("\n");
            }
            cursor += dur;
        }
        Path ass = dir.resolve("subtitles.ass");
        Files.writeString(ass, sb.toString(), StandardCharsets.UTF_8);
        return ass;
    }

    private void burnSubtitles(String input, Path ass, String output, Path dir) throws Exception {
        String vf = "subtitles=" + ass.getFileName().toString();
        run(List.of(ffmpeg(), "-y", "-i", input, "-vf", vf,
                "-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-pix_fmt", "yuv420p",
                "-an", output), dir);
    }

    /**
     * BGM：仅当上传目录存在 bgm/{名称}.mp3 时混音，否则导出无声视频（不阻塞合成）。
     */
    private boolean applyBgm(String input, Path output, Path dir, JSONObject config) throws Exception {
        String bgm = config.getStr("bgm", "off");
        if (bgm == null || bgm.isBlank() || "off".equalsIgnoreCase(bgm) || "none".equalsIgnoreCase(bgm)) {
            run(List.of(ffmpeg(), "-y", "-i", input, "-c", "copy", output.toAbsolutePath().toString()), dir);
            return false;
        }
        Path bgmFile = Paths.get(storageProperties.getUploadDir(), "bgm", bgm + ".mp3");
        if (!Files.exists(bgmFile)) {
            log.info("BGM素材不存在，跳过混音: {}", bgmFile);
            run(List.of(ffmpeg(), "-y", "-i", input, "-c", "copy", output.toAbsolutePath().toString()), dir);
            return false;
        }
        Path localBgm = dir.resolve("bgm.mp3");
        if (!bgmFile.toAbsolutePath().equals(localBgm.toAbsolutePath())) {
            Files.copy(bgmFile, localBgm);
        }
        run(List.of(ffmpeg(), "-y", "-i", input, "-stream_loop", "-1", "-i", "bgm.mp3",
                "-filter_complex", "[1:a]volume=0.18[a]",
                "-map", "0:v", "-map", "[a]",
                "-c:v", "copy", "-c:a", "aac", "-b:a", "128k", "-shortest",
                output.toAbsolutePath().toString()), dir);
        return true;
    }

    private void extractCover(Path video, Path cover, Path workDir) throws Exception {
        run(List.of(ffmpeg(), "-y", "-i", video.toAbsolutePath().toString(),
                "-frames:v", "1", "-q:v", "2", cover.toAbsolutePath().toString()), workDir);
    }

    private void run(List<String> command, Path workDir) throws Exception {
        log.debug("执行ffmpeg: {}", String.join(" ", command));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workDir.toFile());
        builder.redirectErrorStream(true);
        Path logFile = workDir.resolve("ffmpeg.log");
        builder.redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        Process process = builder.start();
        boolean finished = process.waitFor(PROCESS_TIMEOUT_MINUTES, TimeUnit.MINUTES);
        if (!finished) {
            process.destroyForcibly();
            throw new IllegalStateException("ffmpeg 执行超时: " + command.get(command.size() - 1));
        }
        int exit = process.exitValue();
        if (exit != 0) {
            String tail = tailLog(logFile);
            throw new IllegalStateException("ffmpeg 执行失败(exit=" + exit + "): " + tail);
        }
    }

    private String tailLog(Path logFile) {
        try {
            List<String> lines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - 8);
            return String.join(" | ", lines.subList(from, lines.size()));
        } catch (Exception e) {
            return "无法读取ffmpeg日志";
        }
    }

    private Path materialize(String url, Path dir, String name) throws Exception {
        String prefix = storageProperties.getAccessPrefix();
        if (url.startsWith("http://") || url.startsWith("https://")) {
            Path target = dir.resolve(name);
            long size = HttpUtil.downloadFile(url, target.toFile());
            if (size <= 0) {
                throw new IllegalStateException("下载分镜视频失败: " + url);
            }
            return target;
        }
        String rel = url;
        if (rel.startsWith(prefix + "/")) {
            rel = rel.substring(prefix.length() + 1);
        }
        int q = rel.indexOf('?');
        if (q >= 0) {
            rel = rel.substring(0, q);
        }
        Path source = Paths.get(storageProperties.getUploadDir()).resolve(rel).normalize();
        if (!Files.exists(source)) {
            throw new IllegalStateException("分镜视频文件不存在: " + url);
        }
        Path target = dir.resolve(name);
        Files.copy(source, target);
        return target;
    }

    private JSONObject parseConfig(String json) {
        if (json == null || json.isBlank()) {
            return new JSONObject();
        }
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private void mark(VideoRenderJob job, VideoProject project, String status, String stage, int progress) {
        VideoRenderJob update = new VideoRenderJob();
        update.setId(job.getId());
        update.setStatus(status);
        update.setStage(stage);
        update.setProgress(progress);
        if ("RUNNING".equals(status) && job.getStartedAt() == null) {
            update.setStartedAt(LocalDateTime.now());
        }
        renderJobMapper.updateById(update);

        VideoProject projectUpdate = new VideoProject();
        projectUpdate.setId(project.getId());
        projectUpdate.setStatus("COMPOSING");
        projectUpdate.setProgress(Math.min(99, progress));
        projectMapper.updateById(projectUpdate);
    }

    private void fail(VideoRenderJob job, VideoProject project, String message) {
        String msg = message == null ? "合成失败" : (message.length() > 900 ? message.substring(0, 900) : message);
        if (job != null) {
            VideoRenderJob update = new VideoRenderJob();
            update.setId(job.getId());
            update.setStatus("FAILED");
            update.setErrorMsg(msg);
            update.setFinishedAt(LocalDateTime.now());
            renderJobMapper.updateById(update);
        }
        if (project != null) {
            VideoProject projectUpdate = new VideoProject();
            projectUpdate.setId(project.getId());
            projectUpdate.setStatus("SHOTS_READY");
            projectUpdate.setErrorMsg(msg);
            projectMapper.updateById(projectUpdate);
        }
    }

    private void cleanup(Path dir) {
        try {
            File[] files = dir.toFile().listFiles();
            if (files != null) {
                for (File file : files) {
                    File[] nested = file.listFiles();
                    if (nested != null) {
                        for (File n : nested) {
                            Files.deleteIfExists(n.toPath());
                        }
                    }
                    Files.deleteIfExists(file.toPath());
                }
            }
            Files.deleteIfExists(dir);
        } catch (Exception e) {
            log.debug("清理合成临时目录失败: {}", dir);
        }
    }

    private String formatAssTime(double seconds) {
        int total = (int) Math.floor(seconds);
        int h = total / 3600;
        int m = (total % 3600) / 60;
        int s = total % 60;
        int cs = (int) Math.round((seconds - total) * 100);
        if (cs > 99) {
            cs = 99;
        }
        return String.format(Locale.ROOT, "%d:%02d:%02d.%02d", h, m, s, cs);
    }

    private String escapeAss(String text) {
        return text.replace("\\", "\\\\")
                .replace("{", "（")
                .replace("}", "）")
                .replace("\r", " ")
                .replace("\n", "\\N")
                .trim();
    }

    private int resolveWidth(String aspectRatio) {
        if ("16:9".equals(aspectRatio)) {
            return 1920;
        }
        if ("1:1".equals(aspectRatio)) {
            return 1080;
        }
        return 1080;
    }

    private int resolveHeight(String aspectRatio) {
        if ("16:9".equals(aspectRatio)) {
            return 1080;
        }
        if ("1:1".equals(aspectRatio)) {
            return 1080;
        }
        return 1920;
    }
}
