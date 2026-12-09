package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户产品埋点事件。
 */
@Data
@TableName("user_product_event")
@Schema(description = "用户产品埋点事件")
public class UserProductEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    @Schema(description = "事件名称")
    private String eventName;

    @Schema(description = "页面路径")
    private String page;

    @Schema(description = "关联任务ID")
    private Long taskId;

    @Schema(description = "事件属性(JSON)")
    private String properties;

    private LocalDateTime createdAt;
}
