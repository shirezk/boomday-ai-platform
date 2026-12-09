package com.marketing.generator.dto.draft;

import com.marketing.generator.entity.ContentDraft;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 草稿视图对象。
 */
@Data
@Schema(description = "草稿视图")
public class DraftVO {

    @Schema(description = "主键")
    private Long id;

    @Schema(description = "草稿标题")
    private String title;

    @Schema(description = "草稿内容(包含平台/参数/生成内容等JSON字符串)")
    private String content;

    @Schema(description = "目标平台")
    private String platform;

    @Schema(description = "最后编辑时间")
    private LocalDateTime lastEditedAt;

    @Schema(description = "创建时间")
    private LocalDateTime createdAt;

    @Schema(description = "是否已发布")
    private Boolean published = false;

    @Schema(description = "关联发布流ID")
    private Long publishFlowId;

    @Schema(description = "原帖链接")
    private String postUrl;

    public static DraftVO from(ContentDraft entity) {
        if (entity == null) {
            return null;
        }
        DraftVO vo = new DraftVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setContent(entity.getContent());
        vo.setPlatform(entity.getPlatform());
        vo.setLastEditedAt(entity.getLastEditedAt());
        vo.setCreatedAt(entity.getCreatedAt());
        return vo;
    }
}
