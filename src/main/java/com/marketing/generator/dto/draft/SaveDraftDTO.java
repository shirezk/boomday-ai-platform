package com.marketing.generator.dto.draft;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 保存草稿请求。
 * id 为空则新建，非空则更新（更新时会校验所属用户）。
 */
@Data
@Schema(description = "保存草稿请求")
public class SaveDraftDTO {

    @Schema(description = "草稿ID(更新时传入，新建时为空)")
    private Long id;

    @Schema(description = "草稿标题")
    private String title;

    @Schema(description = "草稿内容(包含平台/参数/生成内容等JSON字符串)")
    private String content;

    @Schema(description = "目标平台")
    private String platform;
}
