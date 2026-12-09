package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容举报记录
 */
@Data
@TableName("content_report")
@Schema(description = "内容举报记录")
public class ContentReport {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "举报类型: content/image/video")
    private String reportType;

    @Schema(description = "目标类型: task/case/comment 等")
    private String targetType;

    @Schema(description = "目标ID")
    private String targetId;

    @Schema(description = "举报人展示名")
    private String reporter;

    @Schema(description = "举报人用户ID")
    private Long reporterId;

    @Schema(description = "举报原因")
    private String reason;

    @Schema(description = "状态: pending/resolved/rejected")
    private String status;

    @Schema(description = "处理人ID")
    private Long handlerId;

    @Schema(description = "处理人名称")
    private String handlerName;

    @Schema(description = "处理备注")
    private String handleRemark;

    @Schema(description = "处理时间")
    private LocalDateTime handledAt;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
