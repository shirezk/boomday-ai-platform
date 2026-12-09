package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("prompt_variant")
public class PromptVariant {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long experimentId;

    private String variantKey;

    private String content;

    private Integer weight;

    private Integer isControl;

    private LocalDateTime createdAt;
}
