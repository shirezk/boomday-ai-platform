-- ============================================================
-- V120__admin_governance_and_finance_fixes.sql
-- 管理后台治理与账务补全：
--   1. 补齐管理端细粒度权限码，并授权给超级管理员角色；
--   2. 操作日志补充请求路径与结果字段，支撑审计筛选；
--   3. 告警补充处理人、备注与处理时间；
--   4. 发票补充发票号、文件地址与驳回原因；
--   5. 工单补充处理人与处理时间；
--   6. 新增会员月度积分发放记录表，保证发放幂等。
-- 幂等：权限使用 NOT EXISTS，表使用 IF NOT EXISTS；列只在本迁移执行一次。
-- ============================================================

-- 1. 管理端权限码
INSERT INTO sys_permission (code, name, description, platform)
SELECT v.code, v.name, v.description, '管理后台'
FROM (
    SELECT 'admin:membership:view' AS code, '会员管理-查看' AS name, '查看会员等级、订单与权益' AS description
    UNION ALL SELECT 'admin:membership:edit', '会员管理-编辑', '调整会员等级、权益与订单退款'
    UNION ALL SELECT 'admin:audit:view', '内容审核-查看', '查看内容审核记录与规则'
    UNION ALL SELECT 'admin:audit:handle', '内容审核-处理', '复核、批量复核与规则维护'
    UNION ALL SELECT 'admin:publish:view', '发布审核-查看', '查看发布审核队列与内容'
    UNION ALL SELECT 'admin:publish:handle', '发布审核-处理', '通过或拒绝发布内容'
    UNION ALL SELECT 'admin:queue:view', '队列监控-查看', '查看队列统计、任务与死信'
    UNION ALL SELECT 'admin:queue:handle', '队列监控-处理', '重试或丢弃队列任务'
    UNION ALL SELECT 'admin:payment:view', '支付配置-查看', '查看支付渠道配置'
    UNION ALL SELECT 'admin:payment:edit', '支付配置-编辑', '修改支付渠道配置'
    UNION ALL SELECT 'admin:channel:view', '频道管理-查看', '查看内容频道'
    UNION ALL SELECT 'admin:channel:edit', '频道管理-编辑', '维护内容频道'
    UNION ALL SELECT 'admin:voice:view', '语音音色-查看', '查看语音音色库'
    UNION ALL SELECT 'admin:voice:edit', '语音音色-编辑', '维护语音音色库'
    UNION ALL SELECT 'admin:mcp:view', 'MCP配置-查看', '查看 MCP 集成配置'
    UNION ALL SELECT 'admin:mcp:edit', 'MCP配置-编辑', '修改 MCP 集成配置'
    UNION ALL SELECT 'admin:points:view', '功能积分-查看', '查看功能积分配置'
    UNION ALL SELECT 'admin:points:edit', '功能积分-编辑', '维护功能积分配置'
    UNION ALL SELECT 'admin:support:view', '工单管理-查看', '查看用户工单'
    UNION ALL SELECT 'admin:support:handle', '工单管理-处理', '回复与关闭用户工单'
    UNION ALL SELECT 'admin:finance:invoice', '发票管理', '开具、驳回与红冲发票'
    UNION ALL SELECT 'admin:market:edit', '应用市场-编辑', '发布、下线与审核应用模板'
    UNION ALL SELECT 'admin:tasks:manage', '任务审计-处理', '取消、重跑与导出任务'
    UNION ALL SELECT 'admin:data:view', '数据看板-查看', '查看高级数据看板'
) v
WHERE NOT EXISTS (SELECT 1 FROM sys_permission p WHERE p.code = v.code);

-- 超级管理员拥有全部管理后台权限（含本迁移新增）
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sys_role r, sys_permission p
WHERE r.code = 'super_admin' AND p.platform = '管理后台'
  AND NOT EXISTS (SELECT 1 FROM sys_role_permission rp WHERE rp.role_id = r.id AND rp.permission_id = p.id);

-- 2. 操作日志补字段
ALTER TABLE operation_logs
    ADD COLUMN request_path VARCHAR(255) DEFAULT NULL COMMENT '请求路径' AFTER ip,
    ADD COLUMN result VARCHAR(16) NOT NULL DEFAULT 'success' COMMENT '结果: success/failure' AFTER request_path,
    ADD KEY idx_op_logs_result (result);

-- 3. 告警处理信息
ALTER TABLE system_alerts
    ADD COLUMN handler_id BIGINT DEFAULT NULL COMMENT '处理人ID' AFTER status,
    ADD COLUMN handler_name VARCHAR(64) DEFAULT NULL COMMENT '处理人名称' AFTER handler_id,
    ADD COLUMN handle_remark VARCHAR(500) DEFAULT NULL COMMENT '处理备注' AFTER handler_name,
    ADD COLUMN handled_at DATETIME DEFAULT NULL COMMENT '处理时间' AFTER handle_remark;

-- 4. 发票处理信息
ALTER TABLE invoice_request
    ADD COLUMN invoice_no VARCHAR(64) DEFAULT NULL COMMENT '发票号' AFTER status,
    ADD COLUMN file_url VARCHAR(500) DEFAULT NULL COMMENT '发票文件地址' AFTER invoice_no,
    ADD COLUMN reject_reason VARCHAR(500) DEFAULT NULL COMMENT '驳回原因' AFTER file_url,
    ADD COLUMN handled_by BIGINT DEFAULT NULL COMMENT '处理人' AFTER reject_reason,
    ADD COLUMN handled_at DATETIME DEFAULT NULL COMMENT '处理时间' AFTER handled_by;

-- 5. 工单处理信息
ALTER TABLE help_ticket
    ADD COLUMN handler_id BIGINT DEFAULT NULL COMMENT '处理人ID' AFTER reply,
    ADD COLUMN handler_name VARCHAR(64) DEFAULT NULL COMMENT '处理人名称' AFTER handler_id,
    ADD COLUMN handled_at DATETIME DEFAULT NULL COMMENT '处理时间' AFTER handler_name;

-- 6. 会员月度积分发放记录（user_id + grant_month 唯一，保证幂等）
CREATE TABLE IF NOT EXISTS membership_credit_grant (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL COMMENT '用户ID',
    membership_level INT NOT NULL COMMENT '发放时会员等级',
    grant_month VARCHAR(7) NOT NULL COMMENT '发放月份 yyyy-MM',
    credits INT NOT NULL COMMENT '发放积分',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_credit_grant_user_month (user_id, grant_month),
    KEY idx_credit_grant_month (grant_month)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会员月度积分发放记录';
