package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("data_sources")
@Schema(description = "数据分析-数据源配置")
public class DataSource {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "所属用户ID")
    private Long userId;

    @Schema(description = "数据源名称")
    private String name;

    @Schema(description = "数据库类型: mysql/postgresql")
    private String dbType;

    @Schema(description = "主机地址")
    private String host;

    @Schema(description = "端口")
    private Integer port;

    @Schema(description = "数据库名")
    private String databaseName;

    @Schema(description = "用户名")
    private String username;

    @JsonIgnore
    @Schema(description = "密码(AES加密存储)", hidden = true)
    private String password;

    @Schema(description = "状态: active/inactive")
    private String status;

    @Schema(description = "最近测试连接时间")
    private LocalDateTime lastTestTime;

    @Schema(description = "最近测试结果: success/failed")
    private String lastTestStatus;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
