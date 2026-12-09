package com.marketing.generator.dto.publish;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 日历事件视图对象（用于内容发布日历展示）
 */
@Data
@Schema(description = "日历事件视图")
public class CalendarEventVO {

    @Schema(description = "发布流ID", example = "1001")
    private Long id;

    @Schema(description = "发布标题")
    private String title;

    @Schema(description = "目标平台列表")
    private List<String> platforms;

    @Schema(description = "定时发布时间")
    private LocalDateTime scheduledAt;

    @Schema(description = "状态: pending/publishing/completed/partial_success/failed/paused/cancelled")
    private String status;

    @Schema(description = "审核状态: pending/passed/rejected")
    private String auditStatus;

    @Schema(description = "发布正文")
    private String body;

    @Schema(description = "已发布作品的来源链接（按平台）")
    private List<SourceLink> sourceLinks = new ArrayList<>();

    /**
     * 发布作品来源链接。
     */
    @Data
    @Schema(description = "来源链接")
    public static class SourceLink {

        @Schema(description = "平台代码")
        private String platform;

        @Schema(description = "原帖地址")
        private String url;

        public SourceLink() {
        }

        public SourceLink(String platform, String url) {
            this.platform = platform;
            this.url = url;
        }
    }
}
