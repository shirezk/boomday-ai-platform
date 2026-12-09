package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "小红书发布前质检请求")
public class XhsReviewRequest {

    @Schema(description = "笔记标题", example = "早八人5分钟通勤妆，终于不卡粉了")
    private String title;

    @Schema(description = "笔记正文")
    private String body;

    @Schema(description = "话题标签")
    private List<String> tags;

    @Schema(description = "内容场景", example = "美妆护肤")
    private String scene;

    @Schema(description = "核心搜索词(可选)", example = "通勤妆")
    private String keyword;
}
