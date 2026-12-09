package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("kb_segments")
@Schema(description = "知识库分段")
public class KbSegment {

    @TableId(type = IdType.AUTO)
    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "文档ID")
    private Long docId;

    @Schema(description = "分段序号")
    private Integer segmentIndex;

    @Schema(description = "分段内容")
    private String content;

    @Schema(description = "字符数")
    private Integer charCount;

    @Schema(description = "向量嵌入(JSON字符串)")
    @TableField("vector_embedding")
    private String vectorEmbedding;

    @Schema(description = "向量数据库ID")
    private String vectorId;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @TableField(exist = false)
    @Schema(description = "相似度分数(检索时使用)")
    private Float score;

    @TableField(exist = false)
    @Schema(description = "文档标题(检索时使用)")
    private String docTitle;
}
