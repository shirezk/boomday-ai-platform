package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("case_embedding")
@Schema(description = "案例向量嵌入")
public class CaseEmbedding {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "案例ID")
    private Long caseId;

    @Schema(description = "向量嵌入(JSON float数组)")
    private String embedding;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
