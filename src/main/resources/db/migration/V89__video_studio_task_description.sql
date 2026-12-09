-- V89: 补全 AI短视频工作室分镜视频任务的历史说明，便于在任务历史中识别所属项目与镜头
UPDATE gen_task t
JOIN video_shot s ON s.gen_task_id = t.id
JOIN video_project p ON p.id = s.project_id
SET t.user_prompt = CONCAT(
        '项目：',
        COALESCE(NULLIF(p.title, ''), NULLIF(p.topic, ''), '未命名项目'),
        CASE
            WHEN p.topic IS NOT NULL AND p.topic <> ''
                 AND p.topic <> COALESCE(NULLIF(p.title, ''), p.topic)
            THEN CONCAT('｜主题：', p.topic)
            ELSE ''
        END,
        '｜分镜 ',
        COALESCE(CAST(s.shot_no AS CHAR), s.shot_key),
        CASE
            WHEN COALESCE(NULLIF(s.scene, ''), NULLIF(s.narration, ''), NULLIF(s.subtitle, ''), NULLIF(s.image_prompt, '')) IS NULL
            THEN ''
            ELSE CONCAT('：', LEFT(COALESCE(NULLIF(s.scene, ''), NULLIF(s.narration, ''), NULLIF(s.subtitle, ''), s.image_prompt), 80))
        END
    )
WHERE t.module = 'video_studio'
  AND t.task_type = 'video_agent_video'
  AND (t.user_prompt IS NULL
       OR t.user_prompt = ''
       OR t.user_prompt LIKE '分镜视频:%'
       OR t.user_prompt LIKE '分镜视频：%');
