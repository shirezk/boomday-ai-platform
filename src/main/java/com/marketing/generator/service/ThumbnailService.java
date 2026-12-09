package com.marketing.generator.service;

import com.marketing.generator.dto.StoredObject;

/**
 * B4 图片缩略图生成。仅处理可被 ImageIO 解码的位图，失败返回 null 不影响主流程。
 */
public interface ThumbnailService {

    /**
     * 为已存储的图片生成缩略图；非图片或解码失败返回 null。
     */
    StoredObject generate(String objectKey, String contentType);
}
