package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容草稿实体。
 * content 字段以 JSON 字符串形式存储生成参数与结果
 * （包含平台、品牌、热点、提示词、生成内容等）。
 */
@Data
@TableName("content_draft")
@Schema(description = "内容草稿")
public class ContentDraft {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "草稿标题")
    private String title;

    @Schema(description = "草稿内容(包含平台/参数/生成内容等)")
    private String content;

    @Schema(description = "目标平台")
    private String platform;

    @Schema(description = "最后编辑时间")
    private LocalDateTime lastEditedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
