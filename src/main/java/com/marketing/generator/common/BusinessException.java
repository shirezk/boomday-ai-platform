package com.marketing.generator.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

@Getter
@Schema(description = "业务异常")
public class BusinessException extends RuntimeException {

    @Schema(description = "错误码", example = "500")
    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BusinessException(String message) {
        this(500, message);
    }
}
