package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员操作日志
 */
@Data
@TableName("operation_logs")
@Schema(description = "管理员操作日志")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "管理员ID")
    private Long adminId;

    @Schema(description = "管理员用户名")
    private String adminUsername;

    @Schema(description = "操作模块")
    private String module;

    @Schema(description = "操作动作")
    private String action;

    @Schema(description = "操作目标类型")
    private String targetType;

    @Schema(description = "操作目标ID")
    private String targetId;

    @Schema(description = "操作详情(JSON字符串)")
    private String detail;

    @Schema(description = "操作IP地址")
    private String ip;

    @Schema(description = "请求路径")
    private String requestPath;

    @Schema(description = "结果: success/failure")
    private String result;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
