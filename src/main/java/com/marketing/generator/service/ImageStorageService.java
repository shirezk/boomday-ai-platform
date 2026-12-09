package com.marketing.generator.service;

import cn.hutool.http.HttpUtil;
import com.marketing.generator.config.StorageProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class ImageStorageService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageProperties storageProperties;

    public ImageStorageService(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    public List<String> downloadAndSave(Long taskId, List<String> remoteUrls) {
        List<String> result = new ArrayList<>();
        if (remoteUrls == null || remoteUrls.isEmpty()) {
            return result;
        }
        String date = LocalDate.now().format(DATE_FMT);
        Path dir = Paths.get(storageProperties.getUploadDir(), "images", date);
        try {
            Files.createDirectories(dir);
        } catch (Exception e) {
            log.error("创建图片存储目录失败: {}", dir, e);
            return new ArrayList<>(remoteUrls);
        }

        for (String url : remoteUrls) {
            if (url == null || url.isBlank()) {
                continue;
            }
            if (url.startsWith(storageProperties.getAccessPrefix())) {
                result.add(url);
                continue;
            }
            try {
                String ext = resolveExt(url);
                String filename = taskId + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
                File target = dir.resolve(filename).toFile();
                long size = HttpUtil.downloadFile(url, target);
                if (size <= 0) {
                    log.warn("图片下载为空, 保留原URL: {}", url);
                    result.add(url);
                    continue;
                }
                String access = joinUrl(storageProperties.getAccessPrefix(), "images", date, filename);
                result.add(access);
            } catch (Exception e) {
                log.error("图片下载失败, 保留原URL: {}", url, e);
                result.add(url);
            }
        }
        return result;
    }

    private String resolveExt(String url) {
        try {
            String path = url.split("\\?")[0];
            int dot = path.lastIndexOf('.');
            if (dot >= 0 && dot < path.length() - 1) {
                String ext = path.substring(dot).toLowerCase();
                if (ext.matches("\\.(jpg|jpeg|png|webp|gif|bmp)")) {
                    return ext;
                }
            }
        } catch (Exception ignored) {
        }
        return ".jpg";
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
