package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 敏感词
 */
@Data
@TableName("sensitive_words")
@Schema(description = "敏感词")
public class SensitiveWord {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "敏感词")
    private String word;

    @Schema(description = "分类: politics/porn/violence/ad/abuse/general")
    private String category;

    @Schema(description = "级别: block/warning/general")
    private String level;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
