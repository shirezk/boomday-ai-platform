package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.dto.HotTopicVO;
import com.marketing.generator.service.HotTopicService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "热点话题")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/hot-topics")
public class HotTopicController {

    private final HotTopicService hotTopicService;

    public HotTopicController(HotTopicService hotTopicService) {
        this.hotTopicService = hotTopicService;
    }

    @Operation(summary = "平台实时热点", description = "按所选平台返回实时热榜话题，失败时降级为最近结果或推荐话题")
    @GetMapping
    public Result<HotTopicVO> topics(
            @Parameter(description = "平台名称: 小红书/抖音/B站/微博/公众号/知乎")
            @RequestParam(required = false) String platform,
            @Parameter(description = "是否强制刷新(跳过 5 分钟缓存)")
            @RequestParam(required = false, defaultValue = "false") boolean refresh) {
        return Result.success(hotTopicService.getTopics(platform, refresh));
    }
}
