package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Schema(description = "多平台批量生成结果（A3 一稿多平台）")
public class BatchGenerateResult {

    @Schema(description = "各平台生成成功结果: platform -> GenerateResult")
    private Map<String, GenerateResult> successes = new LinkedHashMap<>();

    @Schema(description = "各平台失败原因: platform -> errorMessage")
    private Map<String, String> failures = new LinkedHashMap<>();

    @Schema(description = "本次批量产生的任务ID列表")
    private List<String> taskIds = new ArrayList<>();

    public int getTotal() {
        return successes.size() + failures.size();
    }
}
