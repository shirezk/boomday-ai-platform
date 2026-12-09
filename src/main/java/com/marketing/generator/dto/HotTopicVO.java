package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "平台实时热点话题")
public class HotTopicVO {

    @Schema(description = "平台名称")
    private String platform;

    @Schema(description = "热点话题列表")
    private List<String> items;

    @Schema(description = "是否为实时热点")
    private Boolean realtime;

    @Schema(description = "数据更新时间(毫秒时间戳)")
    private Long updatedAt;

    @Schema(description = "提示信息(降级时返回)")
    private String message;
}
