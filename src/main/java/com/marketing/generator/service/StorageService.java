package com.marketing.generator.service;

import com.marketing.generator.dto.StoredObject;
import org.springframework.core.io.Resource;

import java.io.InputStream;

/**
 * 媒体存储抽象。当前默认本地磁盘实现，后续可切换 S3/MinIO 而不改业务代码。
 */
public interface StorageService {

    /**
     * 保存文件，返回对象 key 与访问 URL。
     */
    StoredObject store(InputStream inputStream, String originalName, String contentType,
                       String subDir, long size) throws Exception;

    /**
     * 读取对象。
     */
    Resource load(String objectKey);

    /**
     * 删除对象（不存在时忽略）。
     */
    void delete(String objectKey);

    /**
     * 存储类型标识：local/s3/minio。
     */
    String storageType();
}
