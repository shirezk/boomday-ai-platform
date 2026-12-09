package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("prompt_exposure")
public class PromptExposure {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long experimentId;

    private Long variantId;

    private String promptCode;

    private Long userId;

    private Long genTaskId;

    private LocalDateTime createdAt;
}
