-- 视频模型参数配置字段（画质/帧率/分辨率/音效）
ALTER TABLE sys_llm_model
  ADD COLUMN video_quality_default VARCHAR(16) DEFAULT 'speed' COMMENT '视频默认画质 speed/quality',
  ADD COLUMN video_quality_options VARCHAR(64) DEFAULT 'speed,quality' COMMENT '画质可选项(逗号分隔)',
  ADD COLUMN video_fps_default INT DEFAULT 30 COMMENT '视频默认帧率 30/60',
  ADD COLUMN video_fps_options VARCHAR(32) DEFAULT '30,60' COMMENT '帧率可选项(逗号分隔)',
  ADD COLUMN video_size_default VARCHAR(16) DEFAULT '1920x1080' COMMENT '视频默认分辨率',
  ADD COLUMN video_size_options VARCHAR(256) DEFAULT '1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160' COMMENT '分辨率可选项(逗号分隔)',
  ADD COLUMN video_audio_default TINYINT DEFAULT 0 COMMENT '默认是否生成AI音效 0否1是',
  ADD COLUMN video_audio_supported TINYINT DEFAULT 1 COMMENT '是否支持AI音效 0不支持1支持';

-- 为现有CogVideoX模型更新默认配置（确保已有视频模型有合理的可选项）
UPDATE sys_llm_model SET
  video_quality_default = 'speed',
  video_quality_options = 'speed,quality',
  video_fps_default = 30,
  video_fps_options = '30,60',
  video_size_default = '1920x1080',
  video_size_options = '1280x720,720x1280,1024x1024,1920x1080,1080x1920,2048x1080,3840x2160',
  video_audio_default = 0,
  video_audio_supported = 1
WHERE model_type = 'video' AND video_quality_default IS NULL;
