package com.marketing.generator.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 常见问题信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "常见问题信息")
public class FaqVO {

    @Schema(description = "所属分类", example = "账号与登录")
    private String category;

    @Schema(description = "问题", example = "如何重置密码？")
    private String question;

    @Schema(description = "答案", example = "在登录页点击“忘记密码”，按邮件引导完成重置。")
    private String answer;
}
