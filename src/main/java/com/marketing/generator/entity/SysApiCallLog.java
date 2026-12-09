package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_api_call_log")
public class SysApiCallLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long apiKeyId;

    private String provider;

    private Integer success;

    private Integer responseMs;

    private LocalDateTime createTime;
}
