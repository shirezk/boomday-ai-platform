-- ============================================================
-- V84__video_product.sql
-- AI短视频工作室：商品视频能力
-- 1. video_project 增加商品信息（名称/卖点/外观/商品图URL列表）
-- 2. video_shot 增加商品出镜、商品细节、参考图与首帧标记
-- ============================================================

ALTER TABLE video_project
    ADD COLUMN product_name VARCHAR(120) DEFAULT NULL COMMENT '商品名称' AFTER topic,
    ADD COLUMN product_selling_points VARCHAR(1000) DEFAULT NULL COMMENT '核心卖点(每行一条)' AFTER product_name,
    ADD COLUMN product_description TEXT DEFAULT NULL COMMENT '商品外观描述(颜色/材质/包装/形状)' AFTER product_selling_points,
    ADD COLUMN product_images_json TEXT DEFAULT NULL COMMENT '商品图URL数组JSON(最多3张,首张为主图)' AFTER product_description;

ALTER TABLE video_shot
    ADD COLUMN product_detail VARCHAR(1000) DEFAULT NULL COMMENT '该镜头展示的商品细节' AFTER objects,
    ADD COLUMN product_focus TINYINT NOT NULL DEFAULT 0 COMMENT '是否商品出镜: 1是 0否' AFTER product_detail,
    ADD COLUMN product_ref_image VARCHAR(1000) DEFAULT NULL COMMENT '该镜头关键帧使用的商品参考图' AFTER product_focus,
    ADD COLUMN product_first_frame TINYINT NOT NULL DEFAULT 0 COMMENT '是否用商品图作为视频首帧: 1是 0否' AFTER product_ref_image;
