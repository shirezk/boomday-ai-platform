package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "用户LLM模型分配请求")
public class UserLlmAssignDTO {

    @Schema(description = "模型ID数组", example = "[1, 2, 3]")
    private List<Long> modelIds;
}
