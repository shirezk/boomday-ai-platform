package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("gen_task_result")
public class GenTaskResult {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long taskId;

    private String resultType;

    private String content;

    private String imageUrls;

    private String videoUrl;

    private String audioUrl;

    private String coverUrl;

    private LocalDateTime createTime;
}
