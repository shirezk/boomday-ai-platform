package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("market_template_audit")
@Schema(description = "模板审核/操作记录")
public class MarketTemplateAudit {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    @Schema(description = "动作: publish/reject/rollback/update")
    private String action;

    private Long operatorId;

    private String note;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
