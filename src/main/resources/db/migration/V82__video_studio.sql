-- ============================================================
-- V82__video_studio.sql
-- AI短视频工作室（可体验 Demo，正式项目标准）
-- 1. sys_llm_model 补充模型能力/厂商/单价字段（后台可配置，不发版）
-- 2. 新增 video_project / video_shot / video_render_job 三张表
-- 3. 新增合成功能积分编码 video:compose
-- 幂等：CREATE TABLE IF NOT EXISTS + INSERT ... ON DUPLICATE KEY UPDATE
-- 依赖：V51(sys_feature_points)、V61(video_model_params_config)
-- ============================================================

-- ----------------------------
-- 1. 模型能力字段
-- ----------------------------
ALTER TABLE sys_llm_model
    ADD COLUMN vendor_name VARCHAR(64) DEFAULT NULL COMMENT '厂商展示名: MiniMax/智谱/字节' AFTER provider,
    ADD COLUMN video_i2v_supported TINYINT NOT NULL DEFAULT 1 COMMENT '是否支持首帧图生视频: 1支持 0不支持' AFTER video_audio_supported,
    ADD COLUMN video_last_frame_supported TINYINT NOT NULL DEFAULT 0 COMMENT '是否支持尾帧: 1支持 0不支持' AFTER video_i2v_supported,
    ADD COLUMN video_max_shots INT DEFAULT NULL COMMENT '单条成片建议最大镜头数' AFTER video_last_frame_supported,
    ADD COLUMN video_capabilities_json VARCHAR(1000) DEFAULT NULL COMMENT '能力扩展JSON(原生音频/分辨率等)' AFTER video_max_shots,
    ADD COLUMN price_per_second DECIMAL(10,4) DEFAULT NULL COMMENT '第三方成本参考(元/秒)' AFTER video_capabilities_json;

-- ----------------------------
-- 2. 视频项目
-- ----------------------------
CREATE TABLE IF NOT EXISTS video_project (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL COMMENT '用户ID',
    title VARCHAR(120) NOT NULL DEFAULT '' COMMENT '项目标题',
    topic VARCHAR(500) NOT NULL DEFAULT '' COMMENT '视频主题',
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/SCRIPT_GENERATING/SCRIPT_READY/FRAME_GENERATING/FRAMES_READY/SHOT_GENERATING/SHOTS_READY/COMPOSING/SUCCESS/PARTIAL_FAILED/FAILED/CANCELLED',
    progress INT NOT NULL DEFAULT 0 COMMENT '进度 0-100',
    config_json TEXT COMMENT '全部配置(时长/画幅/风格/字幕/BGM/转场等)',
    script_json MEDIUMTEXT COMMENT '最近一次分镜脚本原始JSON',
    character_setting TEXT COMMENT '统一角色设定',
    video_model_id BIGINT DEFAULT NULL COMMENT '视频模型ID',
    image_model_id BIGINT DEFAULT NULL COMMENT '图片模型ID',
    llm_model_code VARCHAR(64) DEFAULT NULL COMMENT '分镜脚本LLM编码',
    aspect_ratio VARCHAR(16) NOT NULL DEFAULT '9:16' COMMENT '画幅',
    total_duration INT NOT NULL DEFAULT 20 COMMENT '成片时长(秒)',
    cover_url VARCHAR(1000) DEFAULT NULL COMMENT '封面URL',
    final_video_url VARCHAR(1000) DEFAULT NULL COMMENT '成片URL',
    error_msg VARCHAR(1000) DEFAULT NULL COMMENT '最近错误',
    estimated_points INT NOT NULL DEFAULT 0 COMMENT '预估积分',
    consumed_points INT NOT NULL DEFAULT 0 COMMENT '已消耗积分',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_video_project_user (user_id, id),
    KEY idx_video_project_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI短视频项目';

-- ----------------------------
-- 3. 视频分镜（镜头）
-- ----------------------------
CREATE TABLE IF NOT EXISTS video_shot (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL COMMENT '项目ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    shot_key VARCHAR(64) NOT NULL COMMENT '分镜业务标识 shot_001',
    shot_no INT NOT NULL DEFAULT 1 COMMENT '分镜序号',
    duration INT NOT NULL DEFAULT 5 COMMENT '镜头时长(秒)',
    scene VARCHAR(200) DEFAULT NULL COMMENT '场景类型',
    lighting VARCHAR(300) DEFAULT NULL COMMENT '光影',
    characters VARCHAR(600) DEFAULT NULL COMMENT '人物',
    objects VARCHAR(400) DEFAULT NULL COMMENT '物品',
    background VARCHAR(400) DEFAULT NULL COMMENT '背景',
    action VARCHAR(600) DEFAULT NULL COMMENT '动作',
    narration VARCHAR(600) DEFAULT NULL COMMENT '口播文案',
    subtitle VARCHAR(300) DEFAULT NULL COMMENT '字幕',
    image_prompt MEDIUMTEXT COMMENT '生图/生视频提示词',
    image_url VARCHAR(1000) DEFAULT NULL COMMENT '关键帧图片URL',
    video_url VARCHAR(1000) DEFAULT NULL COMMENT '分镜视频URL',
    cover_url VARCHAR(1000) DEFAULT NULL COMMENT '分镜封面',
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/IMAGE_GENERATING/IMAGE_READY/VIDEO_QUEUED/VIDEO_GENERATING/VIDEO_READY/FAILED',
    third_party_task_id VARCHAR(128) DEFAULT NULL COMMENT '第三方视频任务ID',
    gen_task_id BIGINT DEFAULT NULL COMMENT '关联生成子任务ID',
    points_cost INT NOT NULL DEFAULT 0 COMMENT '该镜头已扣积分(用于失败退款)',
    error_msg VARCHAR(1000) DEFAULT NULL COMMENT '错误信息',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_video_shot_project (project_id, shot_no),
    KEY idx_video_shot_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='短视频分镜';

-- ----------------------------
-- 4. 合成渲染任务
-- ----------------------------
CREATE TABLE IF NOT EXISTS video_render_job (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT NOT NULL COMMENT '项目ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
    stage VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PREPARE/NORMALIZE/CONCAT/SUBTITLE/AUDIO/EXPORT/DONE',
    progress INT NOT NULL DEFAULT 0 COMMENT '进度 0-100',
    config_json TEXT COMMENT '本次合成配置',
    output_url VARCHAR(1000) DEFAULT NULL COMMENT '成片URL',
    cover_url VARCHAR(1000) DEFAULT NULL COMMENT '封面URL',
    file_size BIGINT DEFAULT NULL COMMENT '文件大小(字节)',
    duration INT DEFAULT NULL COMMENT '成片时长(秒)',
    error_msg VARCHAR(1000) DEFAULT NULL COMMENT '错误信息',
    started_at DATETIME DEFAULT NULL,
    finished_at DATETIME DEFAULT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_video_render_project (project_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='短视频合成任务';

-- ----------------------------
-- 5. 合成积分编码
-- ----------------------------
INSERT INTO sys_feature_points (feature_code, feature_name, module, category, points_cost, enabled, remark) VALUES
('video:compose', '视频合成导出', 'ai_create', 'ai_create', 15, 1, '短视频自动剪辑/字幕/合成单次消耗')
ON DUPLICATE KEY UPDATE feature_name = VALUES(feature_name), module = VALUES(module), category = VALUES(category), remark = VALUES(remark);
