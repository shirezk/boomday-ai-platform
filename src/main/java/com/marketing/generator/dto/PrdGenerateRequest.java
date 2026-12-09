package com.marketing.generator.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PrdGenerateRequest {

    private String idea;
    private String productType;
    private String targetUser;
    private String coreFeatures;
}
