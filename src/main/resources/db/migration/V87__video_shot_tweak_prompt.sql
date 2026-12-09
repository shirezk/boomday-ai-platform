-- V87: 分镜级微调提示词，支持重新生成关键帧/视频时按用户要求调整
ALTER TABLE video_shot
  ADD COLUMN image_tweak_prompt VARCHAR(500) DEFAULT NULL COMMENT '关键帧微调提示词',
  ADD COLUMN video_tweak_prompt VARCHAR(500) DEFAULT NULL COMMENT '视频微调提示词';
