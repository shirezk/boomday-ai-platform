package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("sys_experience_usage")
@Schema(description = "体验模式功能调用计数")
public class ExperienceUsage {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "统计日期")
    private LocalDate usageDate;

    @Schema(description = "功能类别: text/image/video")
    private String category;

    @Schema(description = "当日已调用次数")
    private Integer usedCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
