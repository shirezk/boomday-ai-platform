package com.marketing.generator.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 实时语音识别配置。
 * 供应商、模型、大小限制与限流参数全部集中在此，业务层只依赖 AsrProvider 接口。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.voice.asr")
public class AsrProperties {

    /** 流式接口灰度开关 */
    private boolean streamEnabled = false;

    /** 供应商标识，对应 AsrProvider#provider */
    private String provider = "mimo";

    /** 模型名 */
    private String model = "mimo-v2.5-asr";

    /** 供应商接口地址，便于测试或私有化部署覆盖 */
    private String baseUrl = "https://api.xiaomimimo.com/v1/chat/completions";

    /** 默认语种：auto/zh/en */
    private String language = "auto";

    /** 原始音频大小上限，默认 7MB（Base64 后约 9.3MB，低于 MiMo 10MB 限制） */
    private long maxAudioBytes = 7_340_032L;

    /** 单句最长音频秒数 */
    private int maxUtteranceSeconds = 15;

    /** 流式请求整体超时 */
    private int streamTimeoutMs = 120_000;

    /** 连续无数据超时 */
    private int idleTimeoutMs = 30_000;

    /** 连接超时 */
    private int connectTimeoutMs = 15_000;

    /** 单用户并发路数 */
    private int perUserConcurrency = 1;

    /** 单用户每分钟请求数 */
    private int perUserQpm = 10;

    /** 全局每分钟请求数 */
    private int globalRpm = 60;
}
