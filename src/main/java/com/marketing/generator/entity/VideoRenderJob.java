package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video_render_job")
@Schema(description = "短视频合成任务")
public class VideoRenderJob {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "项目ID")
    private Long projectId;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "PENDING/RUNNING/SUCCESS/FAILED")
    private String status;

    @Schema(description = "PREPARE/NORMALIZE/CONCAT/SUBTITLE/AUDIO/EXPORT/DONE")
    private String stage;

    @Schema(description = "进度 0-100")
    private Integer progress;

    @Schema(description = "本次合成配置")
    private String configJson;

    @Schema(description = "成片URL")
    private String outputUrl;

    @Schema(description = "封面URL")
    private String coverUrl;

    @Schema(description = "文件大小(字节)")
    private Long fileSize;

    @Schema(description = "成片时长(秒)")
    private Integer duration;

    @Schema(description = "错误信息")
    private String errorMsg;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
