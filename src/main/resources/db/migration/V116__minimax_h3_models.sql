-- ============================================================
-- V116__minimax_h3_models.sql
-- 接入 MiniMax-H3 系列视频模型（视频生成 V2 接口 /v2/video_generation）
-- 1) provider 沿用 minimax_video，复用后台已配置的 MiniMax API Key；
-- 2) 分辨率为 V2 档位：H3 支持 768P/2K，Highspeed/Lite 支持 480P/768P；
-- 3) 时长 4~15 秒，文生视频比例为 21:9/16:9/4:3/1:1/3:4/9:16；
-- 4) 单价按官方定价参考：H3 768P ¥0.50/秒、Highspeed 768P ¥0.40/秒、Lite 768P ¥0.26/秒。
-- 幂等：INSERT ... ON DUPLICATE KEY UPDATE（以 code 唯一键判重）
-- ============================================================

INSERT INTO sys_llm_model
(code, name, provider, vendor_name, model_name, model_type, model_subtype,
 points_cost, video_duration, video_aspect_ratio,
 video_quality_default, video_quality_options, video_fps_default, video_fps_options,
 video_size_default, video_size_options, video_audio_default, video_audio_supported,
 video_i2v_supported, video_last_frame_supported, video_max_shots, video_capabilities_json,
 price_per_second, enabled, sort_order, remark)
VALUES
('minimax-h3', 'MiniMax H3 视频模型', 'minimax_video', 'MiniMax', 'MiniMax-H3', 'video', 'text2video',
 30, 15, '9:16',
 'quality', 'quality', 30, '30',
 '768P', '768P,2K', 0, 0,
 1, 1, 6, '{"api":"v2","resolutions":["768P","2K"],"durationMin":4,"durationMax":15,"nativeAudio":true}',
 0.5000, 1, 10, 'H3 高品质版：768P ¥0.50/秒，2K ¥0.80/秒，支持文生/首尾帧/多模态参考'),
('minimax-h3-highspeed', 'MiniMax H3 Highspeed 视频模型', 'minimax_video', 'MiniMax', 'MiniMax-H3-Highspeed', 'video', 'text2video',
 30, 15, '9:16',
 'quality', 'quality', 30, '30',
 '768P', '480P,768P', 0, 0,
 1, 1, 6, '{"api":"v2","resolutions":["480P","768P"],"durationMin":4,"durationMax":15,"nativeAudio":true}',
 0.4000, 1, 11, 'H3 高速版：768P ¥0.40/秒，480P ¥0.26/秒，不支持 2K'),
('minimax-h3-lite', 'MiniMax H3 Lite 视频模型', 'minimax_video', 'MiniMax', 'MiniMax-H3-Lite', 'video', 'text2video',
 30, 15, '9:16',
 'quality', 'quality', 30, '30',
 '768P', '480P,768P', 0, 0,
 1, 1, 6, '{"api":"v2","resolutions":["480P","768P"],"durationMin":4,"durationMax":15,"nativeAudio":true}',
 0.2600, 1, 12, 'H3 轻量版：768P ¥0.26/秒，480P ¥0.16/秒，不支持 2K')
ON DUPLICATE KEY UPDATE
 name = VALUES(name),
 provider = VALUES(provider),
 vendor_name = VALUES(vendor_name),
 model_name = VALUES(model_name),
 model_type = VALUES(model_type),
 model_subtype = VALUES(model_subtype),
 points_cost = VALUES(points_cost),
 video_duration = VALUES(video_duration),
 video_aspect_ratio = VALUES(video_aspect_ratio),
 video_quality_default = VALUES(video_quality_default),
 video_quality_options = VALUES(video_quality_options),
 video_fps_default = VALUES(video_fps_default),
 video_fps_options = VALUES(video_fps_options),
 video_size_default = VALUES(video_size_default),
 video_size_options = VALUES(video_size_options),
 video_audio_default = VALUES(video_audio_default),
 video_audio_supported = VALUES(video_audio_supported),
 video_i2v_supported = VALUES(video_i2v_supported),
 video_last_frame_supported = VALUES(video_last_frame_supported),
 video_max_shots = VALUES(video_max_shots),
 video_capabilities_json = VALUES(video_capabilities_json),
 price_per_second = VALUES(price_per_second),
 enabled = VALUES(enabled),
 sort_order = VALUES(sort_order),
 remark = VALUES(remark);
