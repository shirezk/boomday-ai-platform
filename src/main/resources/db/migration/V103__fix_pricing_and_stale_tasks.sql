-- V103: 修复会员定价异常，并回收长期停留在执行中的僵尸任务

-- Pro 月付价格异常（线上曾出现 ¥0.01/月），恢复为标准定价，避免支付链路按异常金额下单
UPDATE memberships
SET price_monthly = 29.00,
    price_yearly = 299.00
WHERE level = 2
  AND price_monthly IS NOT NULL
  AND price_monthly > 0
  AND price_monthly < 1.00;

-- 免费版不应存在价格，兜底纠正历史脏数据
UPDATE memberships
SET price_monthly = 0.00,
    price_yearly = 0.00
WHERE level = 1
  AND (price_monthly IS NULL OR price_monthly <> 0.00 OR price_yearly IS NULL OR price_yearly <> 0.00);

-- 回收长时间 RUNNING、未提交第三方任务 ID 且没有队列租约的僵尸任务，
-- 让任务历史可以展示失败状态并提供重试入口（视频任务由 VideoStatusScheduler 单独轮询）
UPDATE gen_task
SET status = 'FAILED',
    error_msg = '任务执行超时，已自动终止，请重试',
    last_error = '任务执行超时，已自动终止，请重试',
    finish_time = NOW(),
    duration_ms = TIMESTAMPDIFF(SECOND, create_time, NOW()) * 1000,
    update_time = NOW()
WHERE status = 'RUNNING'
  AND third_party_task_id IS NULL
  AND locked_until IS NULL
  AND create_time < DATE_SUB(NOW(), INTERVAL 2 HOUR);
