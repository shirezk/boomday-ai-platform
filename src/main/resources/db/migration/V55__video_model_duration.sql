ALTER TABLE sys_llm_model ADD COLUMN video_duration INT NULL COMMENT '视频时长限制(秒)' AFTER points_cost;
ALTER TABLE sys_llm_model ADD COLUMN video_aspect_ratio VARCHAR(20) NULL COMMENT '视频宽高比(如 9:16, 16:9)' AFTER video_duration;
