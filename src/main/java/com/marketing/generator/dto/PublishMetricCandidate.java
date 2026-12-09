package com.marketing.generator.dto;

import lombok.Data;

/**
 * A2 指标同步候选记录：join publish_record + publish_flow 取出同步所需字段。
 */
@Data
public class PublishMetricCandidate {
    private Long recordId;
    private Long flowId;
    private String platform;
    private Long accountId;
    private Long userId;
    private Long workspaceId;
}
