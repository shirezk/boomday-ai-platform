package com.marketing.generator.engine;

import com.marketing.generator.dto.GenerateResult;

public interface PlatformProcessor {

    String platform();

    GenerateResult process(GenerateContext ctx);
}
