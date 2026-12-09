package com.marketing.generator.service.impl;

import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.dto.StoredObject;
import com.marketing.generator.service.StorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 本地磁盘存储实现，保持与现有 /files/** 访问方式兼容。
 */
@Slf4j
@Service
public class LocalStorageService implements StorageService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageProperties storageProperties;

    public LocalStorageService(StorageProperties storageProperties) {
        this.storageProperties = storageProperties;
    }

    @Override
    public StoredObject store(InputStream inputStream, String originalName, String contentType,
                              String subDir, long size) throws Exception {
        String dir = (subDir == null || subDir.isBlank()) ? "uploads" : subDir;
        String date = LocalDate.now().format(DATE_FMT);
        String ext = extensionOf(originalName);
        String filename = UUID.randomUUID().toString().replace("-", "") + ext;
        Path targetDir = Paths.get(storageProperties.getUploadDir(), dir, date);
        Files.createDirectories(targetDir);
        Path target = targetDir.resolve(filename);
        Files.copy(inputStream, target);

        String objectKey = dir + "/" + date + "/" + filename;
        String url = joinUrl(storageProperties.getAccessPrefix(), objectKey);
        return new StoredObject(storageType(), objectKey, url,
                size > 0 ? size : Files.size(target));
    }

    @Override
    public Resource load(String objectKey) {
        Path root = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path target = root.resolve(objectKey).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("非法的对象路径");
        }
        return new FileSystemResource(target);
    }

    @Override
    public void delete(String objectKey) {
        try {
            Path root = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
            Path target = root.resolve(objectKey).normalize();
            if (target.startsWith(root)) {
                Files.deleteIfExists(target);
            }
        } catch (Exception e) {
            log.warn("删除本地文件失败, key={}: {}", objectKey, e.getMessage());
        }
    }

    @Override
    public String storageType() {
        return "local";
    }

    private String extensionOf(String originalName) {
        if (originalName == null) {
            return "";
        }
        int dot = originalName.lastIndexOf('.');
        if (dot >= 0 && dot < originalName.length() - 1) {
            String ext = originalName.substring(dot).toLowerCase();
            if (ext.matches("\\.[a-z0-9]{1,6}")) {
                return ext;
            }
        }
        return "";
    }

    private String joinUrl(String prefix, String objectKey) {
        String base = prefix == null ? "/files" : prefix;
        return base.endsWith("/") ? base + objectKey : base + "/" + objectKey;
    }
}
