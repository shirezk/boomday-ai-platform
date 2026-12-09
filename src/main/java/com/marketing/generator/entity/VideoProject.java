package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video_project")
@Schema(description = "AI短视频项目")
public class VideoProject {

    @TableId(type = IdType.AUTO)
    private Long id;

    @Schema(description = "用户ID")
    private Long userId;

    @Schema(description = "项目标题")
    private String title;

    @Schema(description = "视频主题")
    private String topic;

    @Schema(description = "商品名称")
    private String productName;

    @Schema(description = "商品核心卖点(每行一条)")
    private String productSellingPoints;

    @Schema(description = "商品外观描述")
    private String productDescription;

    @Schema(description = "商品图URL数组JSON(首张为主图)")
    private String productImagesJson;

    @Schema(description = "项目状态")
    private String status;

    @Schema(description = "进度 0-100")
    private Integer progress;

    @Schema(description = "全部配置JSON")
    private String configJson;

    @Schema(description = "分镜脚本原始JSON")
    private String scriptJson;

    @Schema(description = "统一角色设定")
    private String characterSetting;

    @Schema(description = "视频模型ID")
    private Long videoModelId;

    @Schema(description = "图片模型ID")
    private Long imageModelId;

    @Schema(description = "分镜脚本LLM编码")
    private String llmModelCode;

    @Schema(description = "画幅")
    private String aspectRatio;

    @Schema(description = "成片时长(秒)")
    private Integer totalDuration;

    @Schema(description = "封面URL")
    private String coverUrl;

    @Schema(description = "成片URL")
    private String finalVideoUrl;

    @Schema(description = "最近错误")
    private String errorMsg;

    @Schema(description = "预估积分")
    private Integer estimatedPoints;

    @Schema(description = "已消耗积分")
    private Integer consumedPoints;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
