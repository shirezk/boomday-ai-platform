package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_prompt_version")
public class SysPromptVersion {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long promptId;

    private String content;

    private String changeSummary;

    private String operator;

    private Integer versionNo;

    private LocalDateTime createTime;
}
