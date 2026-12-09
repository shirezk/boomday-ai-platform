package com.marketing.generator.controller.admin;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.dto.VoiceModelCreateDTO;
import com.marketing.generator.dto.VoiceModelUpdateDTO;
import com.marketing.generator.entity.VoiceModel;
import com.marketing.generator.integration.MimoClient;
import com.marketing.generator.service.VoiceModelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "语音音色库管理")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/admin/voice")
public class AdminVoiceController {

    private static final String DEFAULT_PREVIEW_TEXT = "您好，这是音色试听示例，欢迎使用本平台。";

    private final VoiceModelService voiceModelService;
    private final MimoClient mimoClient;

    public AdminVoiceController(VoiceModelService voiceModelService, MimoClient mimoClient) {
        this.voiceModelService = voiceModelService;
        this.mimoClient = mimoClient;
    }

    @Operation(summary = "音色列表", description = "返回所有音色(含禁用)")
    @GetMapping("/models")
    public Result<List<VoiceModel>> models() {
        return Result.success(voiceModelService.listAll());
    }

    @Operation(summary = "新增音色")
    @PostMapping("/models")
    public Result<Long> create(@RequestBody @Valid VoiceModelCreateDTO dto) {
        return Result.success(voiceModelService.create(dto));
    }

    @Operation(summary = "更新音色")
    @PutMapping("/models/{id}")
    public Result<Void> update(@Parameter(description = "音色ID") @PathVariable Long id,
                               @RequestBody @Valid VoiceModelUpdateDTO dto) {
        voiceModelService.update(id, dto);
        return Result.success();
    }

    @Operation(summary = "删除音色")
    @DeleteMapping("/models/{id}")
    public Result<Void> delete(@Parameter(description = "音色ID") @PathVariable Long id) {
        voiceModelService.delete(id);
        return Result.success();
    }

    @Operation(summary = "切换音色推荐状态")
    @PatchMapping("/models/{id}/recommend")
    public Result<Void> toggleRecommend(@Parameter(description = "音色ID") @PathVariable Long id) {
        voiceModelService.toggleRecommend(id);
        return Result.success();
    }

    @Operation(summary = "音色试听", description = "调用 TTS 以默认示例文案生成试听音频，返回可播放地址")
    @PostMapping("/models/{id}/preview")
    public Result<Map<String, Object>> preview(@Parameter(description = "音色ID") @PathVariable Long id,
                                               @RequestBody(required = false) Map<String, String> body) {
        VoiceModel voice = voiceModelService.listAll().stream()
                .filter(v -> v.getId() != null && v.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new BusinessException(404, "音色不存在"));
        String modelType = StringUtils.hasText(voice.getModelType()) ? voice.getModelType() : "preset";
        String model;
        String voiceDescription = null;
        if ("voicedesign".equals(modelType)) {
            model = MimoClient.MODEL_TTS_VOICEDESIGN;
            voiceDescription = StringUtils.hasText(voice.getDescription())
                    ? voice.getDescription() : voice.getName();
        } else if ("voiceclone".equals(modelType)) {
            throw new BusinessException(400, "音频复刻音色需上传参考音频后才能试听，请使用试听音频URL");
        } else {
            model = MimoClient.MODEL_TTS_PRESET;
        }
        String text = body != null && StringUtils.hasText(body.get("text"))
                ? body.get("text") : DEFAULT_PREVIEW_TEXT;
        String audioUrl = mimoClient.synthesizeSpeech(text, voice.getVoiceId(), model,
                voiceDescription, null, null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("audioUrl", audioUrl);
        result.put("text", text);
        return Result.success(result);
    }
}
