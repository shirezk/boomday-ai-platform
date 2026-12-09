package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "案例导入请求")
public class CaseImportDTO {

    @Schema(description = "所属平台", example = "小红书", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "platform不能为空")
    private String platform;

    @Schema(description = "案例标题", example = "夏季防晒霜种草", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "title不能为空")
    private String title;

    @Schema(description = "案例内容", example = "这款防晒霜 SPF50+ PA++++，质地轻薄不油腻...", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "content不能为空")
    private String content;
}
