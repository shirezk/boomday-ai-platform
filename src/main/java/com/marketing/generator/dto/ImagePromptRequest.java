package com.marketing.generator.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ImagePromptRequest {
    @NotBlank(message = "请输入图片描述")
    private String description;
}
