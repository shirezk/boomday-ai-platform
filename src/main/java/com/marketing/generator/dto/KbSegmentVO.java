package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "知识库分段信息")
public class KbSegmentVO {

    @Schema(description = "分段ID")
    private Long segmentId;

    @Schema(description = "文档ID")
    private Long docId;

    @Schema(description = "文档标题")
    private String docTitle;

    @Schema(description = "分段序号")
    private Integer segmentIndex;

    @Schema(description = "分段内容预览")
    private String contentPreview;

    @Schema(description = "字符数")
    private Integer charCount;

    @Schema(description = "相似度分数")
    private Float score;

    public KbSegmentVO(Long segmentId, Long docId, String docTitle, Integer segmentIndex,
                      String contentPreview, Integer charCount, Float score) {
        this.segmentId = segmentId;
        this.docId = docId;
        this.docTitle = docTitle;
        this.segmentIndex = segmentIndex;
        this.contentPreview = contentPreview;
        this.charCount = charCount;
        this.score = score;
    }

    public KbSegmentVO() {
    }
}
