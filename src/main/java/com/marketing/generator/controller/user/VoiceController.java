package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.config.StorageProperties;
import com.marketing.generator.dto.GenerateResult;
import com.marketing.generator.dto.LlmModelOptionVO;
import com.marketing.generator.dto.RecognitionResult;
import com.marketing.generator.dto.TtsRequestDTO;
import com.marketing.generator.dto.TtsResultVO;
import com.marketing.generator.entity.VoiceModel;
import com.marketing.generator.integration.MimoClient;
import com.marketing.generator.service.AsrService;
import com.marketing.generator.service.FeaturePointsService;
import com.marketing.generator.service.GenTaskService;
import com.marketing.generator.service.PermissionService;
import com.marketing.generator.service.PointsService;
import com.marketing.generator.service.UserLlmService;
import com.marketing.generator.service.VoiceModelService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Tag(name = "语音数字人")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/voice")
public class VoiceController {

    private final VoiceModelService voiceModelService;
    private final MimoClient mimoClient;
    private final PointsService pointsService;
    private final StorageProperties storageProperties;
    private final PermissionService permissionService;
    private final UserLlmService userLlmService;
    private final FeaturePointsService featurePointsService;
    private final GenTaskService genTaskService;
    private final AsrService asrService;

    public VoiceController(VoiceModelService voiceModelService, MimoClient mimoClient,
                           PointsService pointsService, StorageProperties storageProperties,
                           PermissionService permissionService, UserLlmService userLlmService,
                           FeaturePointsService featurePointsService,
                           GenTaskService genTaskService,
                           AsrService asrService) {
        this.voiceModelService = voiceModelService;
        this.mimoClient = mimoClient;
        this.pointsService = pointsService;
        this.storageProperties = storageProperties;
        this.permissionService = permissionService;
        this.userLlmService = userLlmService;
        this.featurePointsService = featurePointsService;
        this.genTaskService = genTaskService;
        this.asrService = asrService;
    }

    /** 模型 → 权限编码映射 */
    private static final Map<String, String> MODEL_PERM_MAP = new HashMap<>();
    static {
        MODEL_PERM_MAP.put(MimoClient.MODEL_TTS_PRESET, "user:voice:tts");
        MODEL_PERM_MAP.put(MimoClient.MODEL_TTS_VOICEDESIGN, "user:voice:tts_design");
        MODEL_PERM_MAP.put(MimoClient.MODEL_TTS_VOICECLONE, "user:voice:tts_clone");
    }

    @Operation(summary = "获取可用的TTS模型列表", description = "根据用户权限返回可用的TTS模型及音色")
    @GetMapping("/tts/models")
    public Result<List<Map<String, Object>>> ttsModels() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        List<String> codes = permissionService.getPermissionCodesByUserId(userId);
        List<Map<String, Object>> models = new java.util.ArrayList<>();
        // 预置音色
        if (codes.contains("user:voice:tts")) {
            Map<String, Object> m = new HashMap<>();
            m.put("model", MimoClient.MODEL_TTS_PRESET);
            m.put("name", "预置音色");
            m.put("description", "使用预置精品音色进行语音合成");
            m.put("icon", "preset");
            List<VoiceModel> voices = voiceModelService.listEnabled(null);
            m.put("voices", voices);
            models.add(m);
        }
        // 文本设计音色
        if (codes.contains("user:voice:tts_design")) {
            Map<String, Object> m = new HashMap<>();
            m.put("model", MimoClient.MODEL_TTS_VOICEDESIGN);
            m.put("name", "文本设计音色");
            m.put("description", "通过文本描述自动生成定制音色");
            m.put("icon", "voicedesign");
            m.put("voices", java.util.Collections.emptyList());
            models.add(m);
        }
        // 音频复刻音色
        if (codes.contains("user:voice:tts_clone")) {
            Map<String, Object> m = new HashMap<>();
            m.put("model", MimoClient.MODEL_TTS_VOICECLONE);
            m.put("name", "音频复刻音色");
            m.put("description", "基于音频样本精准复刻任意音色");
            m.put("icon", "voiceclone");
            m.put("voices", java.util.Collections.emptyList());
            models.add(m);
        }
        return Result.success(models);
    }

    @Operation(summary = "查询当前用户可用的语音类大模型列表", description = "按 modelType 过滤(tts/voice_clone/voice_design)，返回会员等级内可用模型")
    @GetMapping("/llm-models")
    public Result<List<LlmModelOptionVO>> voiceLlmModels(@RequestParam String type) {
        return Result.success(userLlmService.getAvailableModelsByType(SecurityUtil.currentUserId(), type));
    }

    @Operation(summary = "获取已启用音色列表", description = "可选 gender 筛选: male/female/neutral")
    @GetMapping("/models")
    public Result<List<VoiceModel>> models(
            @Parameter(description = "性别筛选(可选)") @RequestParam(required = false) String gender) {
        return Result.success(voiceModelService.listEnabled(gender));
    }

    @Operation(summary = "语音合成(TTS)", description = "文本转语音，支持预置/设计/复刻三种模型，返回音频访问URL")
    @PostMapping("/tts")
    public Result<TtsResultVO> tts(@RequestBody @Valid TtsRequestDTO dto) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        // 确定模型，默认预置音色
        String model = (dto.getModel() == null || dto.getModel().isBlank())
                ? MimoClient.MODEL_TTS_PRESET : dto.getModel();
        // 权限校验：根据模型检查对应权限
        String requiredPerm = MODEL_PERM_MAP.get(model);
        if (requiredPerm == null) {
            throw new BusinessException(400, "不支持的TTS模型: " + model);
        }
        List<String> codes = permissionService.getPermissionCodesByUserId(userId);
        if (codes == null || !codes.contains(requiredPerm)) {
            throw new BusinessException(403, "当前会员等级不支持使用此功能，请升级会员");
        }

        // 预置音色/音频复刻：校验音色是否启用
        String voiceName = dto.getVoiceId();
        if (MimoClient.MODEL_TTS_PRESET.equals(model) || MimoClient.MODEL_TTS_VOICECLONE.equals(model)) {
            if (dto.getVoiceId() != null && !dto.getVoiceId().isBlank()) {
                List<VoiceModel> enabled = voiceModelService.listEnabled(null);
                VoiceModel voice = enabled.stream()
                        .filter(v -> v.getVoiceId().equals(dto.getVoiceId()))
                        .findFirst()
                        .orElse(null);
                if (voice != null) {
                    voiceName = voice.getName();
                }
            }
        }
        if (MimoClient.MODEL_TTS_VOICEDESIGN.equals(model)) {
            voiceName = "文本设计音色";
        }

        String featureCode = "voice_tts";
        int ttsCost = featurePointsService.getCost(featureCode);
        int actualCost = 0;
        if (ttsCost > 0) {
            actualCost = pointsService.deductWithActual(userId, ttsCost, null, "voice",
                    "TTS 语音合成[" + model + "]: " + (voiceName != null ? voiceName : dto.getVoiceId()), "voice");
        }
        Long taskId = genTaskService.createTask(userId, "voice", "tts", featureCode, "语音合成");

        try {
            Map<String, Object> params = new HashMap<>();
            if (dto.getSpeed() != null) params.put("speed", dto.getSpeed());
            if (dto.getPitch() != null) params.put("pitch", dto.getPitch());
            if (dto.getVolume() != null) params.put("volume", dto.getVolume());

            String audioUrl = mimoClient.synthesizeSpeech(
                    dto.getText(), dto.getVoiceId(), model,
                    dto.getVoiceDescription(), dto.getSampleAudioBase64(), params);

            TtsResultVO vo = new TtsResultVO();
            vo.setAudioUrl(audioUrl);
            vo.setPointsCost(actualCost);
            // 保存音频地址，便于任务历史回放和下载
            genTaskService.markSuccess(taskId, GenerateResult.builder().audioUrl(audioUrl).build());
            return Result.success(vo);
        } catch (RuntimeException e) {
            // 合成失败：按实扣积分退款，并把任务标记为失败终态
            if (actualCost > 0) {
                pointsService.recharge(userId, actualCost, "生成失败退还积分", null, featureCode);
            }
            genTaskService.markFailed(taskId, e.getMessage());
            throw e;
        }
    }

    @Operation(summary = "语音识别(ASR)", description = "上传音频文件，返回识别文本与时间戳")
    @PostMapping("/asr")
    public Result<RecognitionResult> asr(@Parameter(description = "音频文件(仅支持mp3/wav)")
                                          @RequestParam("audioFile") MultipartFile audioFile) {
        Long userId = requireUserId();
        requireAsrPermission(userId);
        return Result.success(asrService.recognize(userId, audioFile, "auto"));
    }

    @Operation(summary = "流式语音识别(ASR)", description = "上传单句音频，SSE 返回 delta/final/error")
    @PostMapping(value = "/asr/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter asrStream(@Parameter(description = "音频文件(仅支持mp3/wav，单句≤15秒)")
                                @RequestParam("audioFile") MultipartFile audioFile,
                                @Parameter(description = "语种(auto/zh/en)")
                                @RequestParam(value = "language", required = false) String language,
                                @Parameter(description = "音频时长(毫秒)")
                                @RequestParam(value = "durationMs", required = false) Long durationMs,
                                HttpServletResponse response) {
        Long userId = requireUserId();
        requireAsrPermission(userId);
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        SseEmitter emitter = new SseEmitter(120_000L);
        asrService.streamRecognize(userId, audioFile, language, durationMs, emitter);
        return emitter;
    }

    private Long requireUserId() {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        return userId;
    }

    private void requireAsrPermission(Long userId) {
        List<String> codes = permissionService.getPermissionCodesByUserId(userId);
        if (codes == null || !codes.contains("user:voice:asr")) {
            throw new BusinessException(403, "当前会员等级不支持使用此功能，请升级会员");
        }
    }

    @Operation(summary = "获取生成的音频文件", description = "按 audioId 流式返回音频，供鉴权后播放")
    @GetMapping("/tts/{audioId}/audio")
    public ResponseEntity<Resource> audio(@Parameter(description = "音频ID(不含扩展名)")
                                          @PathVariable String audioId) {
        if (audioId == null || audioId.isBlank() || audioId.contains("..")) {
            throw new BusinessException(400, "audioId 无效");
        }
        Path voiceRoot = Paths.get(storageProperties.getUploadDir(), "voice");
        File matched = findAudio(voiceRoot.toFile(), audioId);
        if (matched == null) {
            throw new BusinessException(404, "音频文件不存在: " + audioId);
        }
        FileSystemResource resource = new FileSystemResource(matched);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, resolveContentType(matched.getName()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + matched.getName() + "\"")
                .contentLength(matched.length())
                .body(resource);
    }

    private File findAudio(File root, String audioId) {
        if (root == null || !root.exists() || !root.isDirectory()) {
            return null;
        }
        File[] children = root.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.isFile()) {
                String name = child.getName();
                String base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
                if (base.equals(audioId)) {
                    return child;
                }
            } else if (child.isDirectory()) {
                File found = findAudio(child, audioId);
                if (found != null) return found;
            }
        }
        return null;
    }

    private String resolveContentType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".wav")) return "audio/wav";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".aac")) return "audio/aac";
        if (lower.endsWith(".ogg")) return "audio/ogg";
        return MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }
}
