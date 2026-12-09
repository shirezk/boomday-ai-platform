package com.marketing.generator.controller;

import com.marketing.generator.service.MediaAssetService;
import com.marketing.generator.service.StorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 签名媒体访问入口。签名非法/过期返回 403，其余交给存储实现读取。
 */
@Tag(name = "媒体访问")
@RestController
@RequestMapping("/api/files")
public class SignedFileController {

    private final MediaAssetService mediaAssetService;
    private final StorageService storageService;

    public SignedFileController(MediaAssetService mediaAssetService,
                                StorageService storageService) {
        this.mediaAssetService = mediaAssetService;
        this.storageService = storageService;
    }

    @Operation(summary = "签名媒体访问")
    @GetMapping("/signed")
    public ResponseEntity<Resource> signed(@RequestParam String key,
                                           @RequestParam long exp,
                                           @RequestParam String sig) {
        if (!mediaAssetService.verify(key, exp, sig)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Resource resource = storageService.load(key);
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }
        MediaType mediaType = MediaTypeFactory.getMediaType(resource)
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300")
                .contentType(mediaType)
                .body(resource);
    }
}
