package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.MediaZipRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 多文件打包下载：解决浏览器对连续多次下载的拦截问题。
 * 仅允许 http/https 公网地址，限制文件数量与大小，避免被滥用。
 */
@Slf4j
@Tag(name = "媒体工具")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/media")
public class MediaZipController {

    private static final int MAX_FILES = 30;
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 150L * 1024 * 1024;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    @Operation(summary = "多文件打包下载", description = "传入图片/视频 URL，服务端抓取后返回 ZIP")
    @PostMapping("/download-zip")
    public ResponseEntity<byte[]> downloadZip(@RequestBody MediaZipRequest request) {
        List<String> urls = request == null ? List.of() : request.getUrls();
        if (urls == null || urls.isEmpty()) {
            throw new BusinessException(400, "没有可下载的文件");
        }
        if (urls.size() > MAX_FILES) {
            throw new BusinessException(400, "单次最多打包 " + MAX_FILES + " 个文件");
        }

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        List<String> failed = new ArrayList<>();
        long totalBytes = 0;
        int success = 0;
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (int i = 0; i < urls.size(); i++) {
                String raw = urls.get(i);
                int index = i + 1;
                try {
                    URI uri = URI.create(String.valueOf(raw).trim());
                    if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                        throw new IllegalArgumentException("仅支持 http/https 文件");
                    }
                    if (isBlockedHost(uri.getHost())) {
                        throw new IllegalArgumentException("不支持的文件地址");
                    }
                    HttpRequest fileRequest = HttpRequest.newBuilder(uri)
                            .timeout(Duration.ofSeconds(25))
                            .GET()
                            .build();
                    HttpResponse<byte[]> response = httpClient.send(fileRequest, HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() != 200) {
                        throw new IllegalStateException("HTTP " + response.statusCode());
                    }
                    byte[] bytes = response.body();
                    if (bytes == null || bytes.length == 0) {
                        throw new IllegalStateException("空文件");
                    }
                    if (bytes.length > MAX_FILE_BYTES) {
                        throw new IllegalStateException("单个文件超过 20MB");
                    }
                    totalBytes += bytes.length;
                    if (totalBytes > MAX_TOTAL_BYTES) {
                        throw new IllegalStateException("文件总大小超过 150MB");
                    }
                    zip.putNextEntry(new ZipEntry(entryName(uri, index)));
                    zip.write(bytes);
                    zip.closeEntry();
                    success++;
                } catch (Exception e) {
                    failed.add(index + ". " + raw + " -> " + e.getMessage());
                }
            }
            if (success == 0) {
                throw new BusinessException(400, "文件下载失败，请稍后重试");
            }
            if (!failed.isEmpty()) {
                zip.putNextEntry(new ZipEntry("failed.txt"));
                zip.write(String.join("\n", failed).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("打包下载失败", e);
            throw new BusinessException(500, "打包下载失败，请稍后重试");
        }

        byte[] data = buffer.toByteArray();
        String name = zipFileName(request.getFilename());
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/zip")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encoded)
                .contentLength(data.length)
                .body(data);
    }

    private String entryName(URI uri, int index) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (name.isEmpty()) {
            name = "file-" + index;
        }
        if (name.length() > 80) {
            String ext = "";
            int dot = name.lastIndexOf('.');
            if (dot > 0 && name.length() - dot <= 10) {
                ext = name.substring(dot);
            }
            name = name.substring(0, 80 - ext.length()) + ext;
        }
        return index + "-" + name;
    }

    private String zipFileName(String filename) {
        String name = filename == null ? "" : filename.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (name.isEmpty()) {
            name = "images";
        }
        if (name.length() > 60) {
            name = name.substring(0, 60);
        }
        return name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name : name + ".zip";
    }

    private boolean isBlockedHost(String host) {
        if (host == null || host.isBlank()) {
            return true;
        }
        String h = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(h) || "0.0.0.0".equals(h) || "::1".equals(h) || h.endsWith(".local")) {
            return true;
        }
        if ("127.0.0.1".equals(h) || h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.")
                || h.startsWith("169.254.")) {
            return true;
        }
        if (h.startsWith("172.")) {
            String[] parts = h.split("\\.");
            if (parts.length > 1) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException ignored) {
                    return false;
                }
            }
        }
        return false;
    }
}
