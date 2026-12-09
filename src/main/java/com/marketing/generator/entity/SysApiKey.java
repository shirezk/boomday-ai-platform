package com.marketing.generator.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_api_key")
@Schema(description = "第三方API密钥")
public class SysApiKey {

    @Schema(description = "主键ID")
    private Long id;

    @Schema(description = "供应商标识(deepseek/minimax_llm/zhipu_embedding/minimax_video/minimax_image/zhipu_video)")
    private String provider;

    @Schema(description = "API密钥(AES密文)")
    private String apiKey;

    @Schema(description = "用途说明")
    private String purpose;

    @Schema(description = "是否启用: 1启用 0禁用")
    private Integer enabled;

    @Schema(description = "是否默认Key: 1是 0否")
    private Integer isDefault;

    @Schema(description = "轮询权重(1-100)")
    private Integer weight;

    @Schema(description = "月度调用额度, 为空不限制")
    private Integer monthlyQuota;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}
