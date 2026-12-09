package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "用户通知分页查询")
public class NotificationPageQuery {

    @Schema(description = "页码，默认1")
    private Integer pageNum = 1;

    @Schema(description = "每页条数，默认20")
    private Integer pageSize = 20;

    @Schema(description = "按类型过滤(可选)")
    private String type;

    @Schema(description = "按已读状态过滤(可选): 0未读 1已读")
    private Integer isRead;
}
