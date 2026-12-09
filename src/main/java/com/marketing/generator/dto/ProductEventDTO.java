package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 产品埋点事件请求体。
 */
@Data
@Schema(description = "产品埋点事件")
public class ProductEventDTO {

    @Schema(description = "事件名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String eventName;

    @Schema(description = "页面路径")
    private String page;

    @Schema(description = "关联任务ID")
    private Long taskId;

    @Schema(description = "事件属性")
    private Object properties;
}
