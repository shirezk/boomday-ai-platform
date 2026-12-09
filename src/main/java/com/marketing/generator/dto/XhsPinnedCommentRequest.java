package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "小红书置顶评论生成请求")
public class XhsPinnedCommentRequest {

    private String title;
    private String body;
    private String scene;
    private String city;
}
