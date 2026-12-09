package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@TableName(value = "sys_platform_channel", autoResultMap = true)
@Data
public class SysPlatformChannel {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String platform;

    private String channel;

    @TableField("channel_name")
    private String channelName;

    @TableField("sort_order")
    private Integer sortOrder;

    private Integer enabled;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
