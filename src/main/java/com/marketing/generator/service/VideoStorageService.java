package com.marketing.generator.service;

import cn.hutool.http.HttpUtil;
import com.marketing.generator.config.StorageProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
public class VideoStorageService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageProperties storageProperties;

    public VideoStorageService(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    public String downloadVideo(Long taskId, String remoteUrl) {
        return download(taskId, remoteUrl, "videos", ".mp4");
    }

    public String downloadCover(Long taskId, String remoteUrl) {
        return download(taskId, remoteUrl, "video-covers", ".jpg");
    }

    public String downloadImage(Long refId, String remoteUrl) {
        return download(refId, remoteUrl, "images", ".png");
    }

    /**
     * 将本地存储的图片转换为第三方可直接使用的 JPEG data URL。
     * 第三方（MiniMax / 智谱）无法访问 localhost 或私有地址，因此参考图与首帧必须内联；
     * 只要本地存有 /files 对应文件就转 base64（公网域名解析到内网 IP 时同样适用），
     * 本地无文件时公网地址原样返回，本地相对路径返回 null。
     */
    public String toInlineImage(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String ref = url.trim();
        if (ref.startsWith("data:image/")) {
            return ref;
        }
        boolean remote = ref.startsWith("http://") || ref.startsWith("https://");
        String relativePath = relativePathOf(ref);
        if (relativePath == null) {
            return ref;
        }
        Path file = Paths.get(storageProperties.getUploadDir(), relativePath);
        if (!Files.exists(file)) {
            log.warn("本地图片不存在, 无法内联: {}", url);
            return remote ? ref : null;
        }
        try {
            byte[] raw = Files.readAllBytes(file);
            byte[] jpeg = toJpeg(raw);
            if (jpeg == null) {
                return "data:" + mimeOf(relativePath) + ";base64," + Base64.getEncoder().encodeToString(raw);
            }
            return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg);
        } catch (Exception e) {
            log.warn("本地图片转内联失败: {}, error={}", url, e.getMessage());
            return remote ? ref : null;
        }
    }

    /**
     * 商品图作视频首帧时，第三方对比例/尺寸有要求：
     * 按目标画幅等比缩放并白底补边，避免拉伸变形或比例校验失败。
     */
    public String toInlineImage(String url, String aspectRatio) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String ref = url.trim();
        if (ref.startsWith("data:image/")) {
            return ref;
        }
        String relativePath = relativePathOf(ref);
        if (relativePath == null) {
            return ref;
        }
        Path file = Paths.get(storageProperties.getUploadDir(), relativePath);
        if (!Files.exists(file)) {
            return toInlineImage(ref);
        }
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(file)));
            if (src == null) {
                return toInlineImage(ref);
            }
            byte[] fitted = fitToAspect(src, aspectRatio);
            return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(fitted);
        } catch (Exception e) {
            log.warn("商品图补边失败, 回退原图内联: {}, error={}", url, e.getMessage());
            return toInlineImage(ref);
        }
    }

    private byte[] fitToAspect(BufferedImage src, String aspectRatio) throws IOException {
        int width = 1080;
        int height = 1920;
        if ("16:9".equals(aspectRatio)) {
            width = 1920;
            height = 1080;
        } else if ("1:1".equals(aspectRatio)) {
            width = 1080;
            height = 1080;
        }
        double scale = Math.min((double) width / src.getWidth(), (double) height / src.getHeight());
        int drawWidth = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int drawHeight = Math.max(1, (int) Math.round(src.getHeight() * scale));
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, (width - drawWidth) / 2, (height - drawHeight) / 2, drawWidth, drawHeight, Color.WHITE, null);
        g.dispose();
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ImageIO.write(out, "jpg", outBytes);
        return outBytes.toByteArray();
    }

    /**
     * 只接受本系统商品图上传接口产出的 /files/products/** 地址。
     */
    public boolean isProductImageUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        String relativePath = relativePathOf(url.trim());
        return relativePath != null && relativePath.startsWith("/products/");
    }

    /**
     * 提取 /files 之后的相对路径，兼容相对地址与任意域名的完整 URL。
     */
    private String relativePathOf(String ref) {
        String prefix = storageProperties.getAccessPrefix();
        if (ref.startsWith(prefix + "/")) {
            return ref.substring(prefix.length());
        }
        if (!ref.startsWith("http://") && !ref.startsWith("https://")) {
            return null;
        }
        try {
            String path = URI.create(ref).getPath();
            if (path != null && path.startsWith(prefix + "/")) {
                return path.substring(prefix.length());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * 统一转 JPEG（第三方对格式要求最宽松的是 JPEG），解码失败返回 null。
     */
    public byte[] toJpeg(byte[] raw) throws Exception {
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(raw));
        if (src == null) {
            return null;
        }
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.drawImage(src, 0, 0, Color.WHITE, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", out);
        return out.toByteArray();
    }

    private String mimeOf(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lower.endsWith(".webp")) {
            return "image/webp";
        }
        return "image/png";
    }

    private String download(Long taskId, String remoteUrl, String subDir, String defaultExt) {
        if (remoteUrl == null || remoteUrl.isBlank()) {
            return remoteUrl;
        }
        if (remoteUrl.startsWith(storageProperties.getAccessPrefix())) {
            return remoteUrl;
        }
        String date = LocalDate.now().format(DATE_FMT);
        Path dir = Paths.get(storageProperties.getUploadDir(), subDir, date);
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            log.error("创建视频存储目录失败: {}", dir, e);
            return remoteUrl;
        }
        try {
            String ext = resolveExt(remoteUrl, defaultExt);
            String filename = taskId + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
            File target = dir.resolve(filename).toFile();
            long size = HttpUtil.downloadFile(remoteUrl, target);
            if (size <= 0) {
                log.warn("视频下载为空, 保留原URL: {}", remoteUrl);
                return remoteUrl;
            }
            return joinUrl(storageProperties.getAccessPrefix(), subDir, date, filename);
        } catch (Exception e) {
            log.error("视频下载失败, 保留原URL: {}", remoteUrl, e);
            return remoteUrl;
        }
    }

    private String resolveExt(String url, String defaultExt) {
        try {
            String path = url.split("\\?")[0];
            int dot = path.lastIndexOf('.');
            if (dot >= 0 && dot < path.length() - 1) {
                String ext = path.substring(dot).toLowerCase();
                if (ext.matches("\\.(mp4|mov|webm|mkv|avi|m4v|jpg|jpeg|png|webp)")) {
                    return ext;
                }
            }
        } catch (Exception ignored) {
        }
        return defaultExt;
    }

    private String joinUrl(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            String seg = part;
            if (sb.length() > 0) {
                if (sb.charAt(sb.length() - 1) == '/') {
                    sb.setLength(sb.length() - 1);
                }
                if (!seg.startsWith("/")) {
                    seg = "/" + seg;
                }
            }
            sb.append(seg);
        }
        return sb.toString();
    }
}
