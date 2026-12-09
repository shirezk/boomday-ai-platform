package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("case_library")
@Schema(description = "案例库")
public class CaseLibrary {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "所属平台")
    private String platform;

    @Schema(description = "案例标题")
    private String title;

    @Schema(description = "案例内容")
    private String content;

    @Schema(description = "品牌")
    private String brand;

    @Schema(description = "标签(逗号分隔)")
    private String tags;

    @Schema(description = "配图URL")
    private String imageUrl;

    @Schema(description = "来源任务ID")
    private Long sourceTaskId;

    @Schema(description = "是否展示: 1是 0否")
    private Integer enabled;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
