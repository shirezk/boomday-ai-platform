package com.marketing.generator.dto;

import com.marketing.generator.common.AesUtil;
import com.marketing.generator.entity.SysApiKey;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "API密钥视图")
public class ApiKeyVO {

    @Schema(description = "主键ID", example = "1")
    private Long id;

    @Schema(description = "供应商标识", example = "deepseek")
    private String provider;

    @Schema(description = "脱敏API密钥(保留末尾4位,其余*)", example = "******abcd")
    private String apiKeyMasked;

    @Schema(description = "用途说明", example = "DeepSeek LLM")
    private String purpose;

    @Schema(description = "是否启用: 1启用 0禁用", example = "1")
    private Integer enabled;

    @Schema(description = "是否默认Key: 1是 0否", example = "0")
    private Integer isDefault;

    @Schema(description = "轮询权重(1-100)", example = "1")
    private Integer weight;

    @Schema(description = "月度调用额度, 为空不限制", example = "10000")
    private Integer monthlyQuota;

    @Schema(description = "备注", example = "正式环境密钥")
    private String remark;

    @Schema(description = "创建时间", example = "2025-06-23T10:00:00")
    private LocalDateTime createTime;

    public static ApiKeyVO from(SysApiKey entity, AesUtil aesUtil) {
        ApiKeyVO vo = new ApiKeyVO();
        vo.setId(entity.getId());
        vo.setProvider(entity.getProvider());
        vo.setApiKeyMasked(mask(aesUtil, entity.getApiKey()));
        vo.setPurpose(entity.getPurpose());
        vo.setEnabled(entity.getEnabled());
        vo.setIsDefault(entity.getIsDefault());
        vo.setWeight(entity.getWeight());
        vo.setMonthlyQuota(entity.getMonthlyQuota());
        vo.setRemark(entity.getRemark());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    private static String mask(AesUtil aesUtil, String cipher) {
        if (cipher == null) {
            return "***";
        }
        String plain;
        try {
            plain = aesUtil.decrypt(cipher);
        } catch (Exception e) {
            return "***";
        }
        if (plain == null || plain.isEmpty()) {
            return "***";
        }
        int len = plain.length();
        if (len <= 4) {
            return "****";
        }
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len - 4; i++) {
            sb.append('*');
        }
        sb.append(plain, len - 4, len);
        return sb.toString();
    }
}
