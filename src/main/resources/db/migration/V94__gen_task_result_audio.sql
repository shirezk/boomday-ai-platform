-- 任务结果增加音频URL：语音合成等音频类结果可在任务历史中回放和下载
ALTER TABLE gen_task_result ADD COLUMN audio_url VARCHAR(512) DEFAULT NULL COMMENT '音频URL' AFTER video_url;
