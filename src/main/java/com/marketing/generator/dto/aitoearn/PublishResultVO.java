package com.marketing.generator.dto.aitoearn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "AiToEarn 发布结果")
public class PublishResultVO {

    @Schema(description = "发布流 ID", example = "1001")
    private Long flowId;

    @Schema(description = "目标平台标识", example = "douyin")
    private String platform;

    @Schema(description = "发布状态: pending / running / success / failed", example = "success")
    private String status;

    @Schema(description = "发布后的内容 URL（成功后返回）")
    private String postUrl;

    @Schema(description = "失败原因（仅 failed 时返回）")
    private String error;

    @Schema(description = "曝光/播放量（A2 指标回收）")
    private Long impressions;

    @Schema(description = "点赞数")
    private Long likes;

    @Schema(description = "评论数")
    private Long comments;

    @Schema(description = "分享数")
    private Long shares;

    @Schema(description = "点击数")
    private Long clicks;

    @Schema(description = "转化数")
    private Long conversions;

    @Schema(description = "花费")
    private BigDecimal spend;

    @Schema(description = "收入")
    private BigDecimal revenue;

    @Schema(description = "该平台原始返回 JSON（A2 落库 raw_json 用）")
    private String rawJson;
}
