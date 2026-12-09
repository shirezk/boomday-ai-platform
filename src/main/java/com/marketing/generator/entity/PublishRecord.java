package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 发布记录。每条发布流下每个平台对应一条记录。
 */
@Data
@TableName("publish_record")
@Schema(description = "发布记录")
public class PublishRecord {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键")
    private Long id;

    @Schema(description = "发布流ID")
    private Long flowId;

    @Schema(description = "平台")
    private String platform;

    @Schema(description = "发布所用平台账号ID(aitoearn_platform_account.id)")
    private Long accountId;

    @Schema(description = "状态: pending/success/failed")
    private String status;

    @Schema(description = "发布后的帖子URL")
    private String postUrl;

    @Schema(description = "帖子ID")
    private String postId;

    @Schema(description = "错误信息")
    private String error;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;
}
