package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("kb_documents")
@Schema(description = "知识库文档")
public class KbDocument {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "文档类型: pdf/word/txt/markdown/excel/webpage/manual")
    private String docType;

    @Schema(description = "文件URL")
    private String fileUrl;

    @Schema(description = "文件大小")
    private Integer fileSize;

    @Schema(description = "文本内容")
    @TableField("content_text")
    private String contentText;

    @Schema(description = "来源URL")
    private String sourceUrl;

    @Schema(description = "索引状态: 1待处理 2处理中 3已索引 4失败")
    private Integer indexStatus;

    @Schema(description = "索引错误信息")
    private String indexError;

    @Schema(description = "索引完成时间")
    private LocalDateTime indexedAt;

    @Schema(description = "分段数量")
    private Integer segmentCount;

    @Schema(description = "文档版本")
    private Integer docVersion;

    @Schema(description = "审核状态: 1待审核 2已通过 3已拒绝")
    private Integer auditStatus;

    @Schema(description = "审核时间")
    private LocalDateTime auditedAt;

    @Schema(description = "审核人ID")
    private Long auditedBy;

    @Schema(description = "状态: 1启用 2禁用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
