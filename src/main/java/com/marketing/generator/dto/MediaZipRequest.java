package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "多文件打包下载请求")
public class MediaZipRequest {

    @Schema(description = "待打包的文件 URL 列表", example = "[\"https://example.com/a.jpg\"]")
    private List<String> urls;

    @Schema(description = "压缩包文件名", example = "images.zip")
    private String filename;
}
