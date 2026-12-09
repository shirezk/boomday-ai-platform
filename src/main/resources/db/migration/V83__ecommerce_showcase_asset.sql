-- ============================================================
-- V83__ecommerce_showcase_asset.sql
-- 电商功能示例图资源表：缓存由平台已配置图片模型生成的示例图片
-- 每个场景 6 个资源：case1_before / case1_after / case2_before /
--                    case2_after / case3_before / case3_after
-- ============================================================

CREATE TABLE IF NOT EXISTS ecommerce_showcase_asset (
  id          BIGINT PRIMARY KEY AUTO_INCREMENT,
  scene_code  VARCHAR(32)  NOT NULL COMMENT '场景编码: product_set/aplus/wearing/replica/detail_page/change_bg/white_bg/multi_view',
  asset_key   VARCHAR(64)  NOT NULL COMMENT '资源键: case1_before 等',
  image_url   VARCHAR(1000) NULL COMMENT '生成后的图片URL',
  status      VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/GENERATING/READY/FAILED',
  error_msg   VARCHAR(500) NULL,
  model_code  VARCHAR(64)  NULL COMMENT '生成使用的图片模型编码',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_scene_asset (scene_code, asset_key),
  KEY idx_scene_status (scene_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
