package com.marketing.generator;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 从零执行全部 Flyway 迁移，校验迁移链路与关键表结构。
 * <p>默认使用 Testcontainers 启动 MySQL；无 Docker 时可通过系统属性直连本机 MySQL：
 * {@code -Dflyway.it.url=jdbc:mysql://127.0.0.1:3307/marketgen_it -Dflyway.it.username=root -Dflyway.it.password=root}。
 * 两者都不可用时跳过，不影响普通单元测试。
 */
class FlywayMigrationTest {

    @Test
    void migrationsApplyCleanlyAndCreateKeySchema() throws Exception {
        String url = System.getProperty("flyway.it.url");
        String username = System.getProperty("flyway.it.username");
        String password = System.getProperty("flyway.it.password");

        MySQLContainer<?> container = null;
        if (url == null) {
            try {
                container = new MySQLContainer<>("mysql:8.0")
                        .withDatabaseName("marketgen")
                        .withUsername("marketgen")
                        .withPassword("marketgen");
                container.start();
                url = container.getJdbcUrl();
                username = container.getUsername();
                password = container.getPassword();
            } catch (Throwable t) {
                Assumptions.abort("Docker 不可用，跳过迁移集成测试: " + t.getMessage());
            }
        }

        try {
            Flyway flyway = Flyway.configure()
                    .dataSource(url, username, password)
                    .locations("classpath:db/migration")
                    .load();

            int executed = flyway.migrate().migrationsExecuted;
            assertTrue(executed > 0, "应执行至少一个迁移脚本");

            MigrationInfo current = flyway.info().current();
            assertNotNull(current, "迁移完成后应存在当前版本");
            assertEquals("80", current.getVersion().getVersion(), "基线最新迁移版本应为 V80");

            try (Connection conn = DriverManager.getConnection(url, username, password)) {
                assertTrue(columnExists(conn, "publish_flow", "audit_status"));
                assertTrue(columnExists(conn, "publish_flow", "next_retry_at"));
                assertTrue(columnExists(conn, "publish_flow", "locked_until"));
                assertTrue(columnExists(conn, "publish_flow", "workspace_id"));
                assertTrue(columnExists(conn, "gen_task", "brand_snapshot"));
                assertTrue(columnExists(conn, "gen_task", "attempt_count"));
                assertTrue(columnExists(conn, "gen_task", "workspace_id"));
                assertTrue(columnExists(conn, "content_metric_daily", "revenue"));
                assertTrue(columnExists(conn, "content_metric_daily", "workspace_id"));
                assertTrue(columnExists(conn, "content_metric_daily", "source"));
                assertTrue(columnExists(conn, "content_metric_daily", "sync_batch"));
                assertTrue(columnExists(conn, "content_metric_daily", "synced_at"));
                assertTrue(columnExists(conn, "brand_profile", "tone"));
                assertTrue(columnExists(conn, "kb_segments", "chunk_index"));
                assertTrue(columnExists(conn, "credit_orders", "seat_count"));
                assertTrue(columnExists(conn, "market_templates", "creator_id"));
                assertTrue(columnExists(conn, "market_templates", "version"));
                assertTrue(columnExists(conn, "market_templates", "variable_schema"));
                assertTrue(tableExists(conn, "market_template_rating"));
                assertTrue(tableExists(conn, "market_template_audit"));
                assertTrue(tableExists(conn, "market_template_version"));
                assertTrue(tableExists(conn, "user_notification"));
                assertTrue(columnExists(conn, "user_notification", "is_read"));
                assertTrue(columnExists(conn, "gen_task", "cancel_requested"));
                assertTrue(tableExists(conn, "audit_appeal"));
                assertTrue(columnExists(conn, "audit_appeal", "status"));
                assertTrue(columnExists(conn, "audit_appeal", "handler_id"));
                assertTrue(columnExists(conn, "sys_user", "mfa_secret"));
                assertTrue(columnExists(conn, "sys_user", "mfa_enabled"));
                assertTrue(tableExists(conn, "workspace_member"));
                assertTrue(columnExists(conn, "workspace_member", "role"));
                assertTrue(columnExists(conn, "credit_orders", "order_type"));
                assertTrue(columnExists(conn, "credit_orders", "target_plan_code"));
                assertTrue(tableExists(conn, "invoice_request"));
                assertTrue(columnExists(conn, "content_metric_daily", "utm_source"));
                assertTrue(columnExists(conn, "content_metric_daily", "landing_page"));
                assertTrue(tableExists(conn, "content_attribution_event"));
                assertTrue(tableExists(conn, "content_metric_hourly"));
                assertTrue(columnExists(conn, "content_metric_hourly", "metric_hour"));
                assertTrue(columnExists(conn, "media_asset", "thumbnail_key"));
                assertTrue(columnExists(conn, "media_asset", "workspace_id"));
                assertTrue(columnExists(conn, "workspace", "storage_quota_alerted_at"));
                assertTrue(indexExists(conn, "market_template_rating", "uk_template_user"));
                assertTrue(indexExists(conn, "market_template_version", "uk_template_version"));
                assertTrue(columnExists(conn, "usage_daily", "workspace_id"));
                assertTrue(columnExists(conn, "workspace", "monthly_budget"));
                assertTrue(columnExists(conn, "invoice_info", "tax_no"));
                assertTrue(columnExists(conn, "publish_record", "account_id"));
                assertTrue(columnExists(conn, "llm_call_log", "prompt_tokens"));
                assertTrue(columnExists(conn, "llm_call_log", "cost_amount"));
                assertTrue(indexExists(conn, "publish_record", "uk_flow_platform"));
                assertTrue(indexExists(conn, "kb_segments", "ft_kb_segments_content"));
                assertTrue(indexExists(conn, "workspace", "uk_workspace_owner"));
            }
        } finally {
            if (container != null) {
                container.stop();
            }
        }
    }

    private boolean columnExists(Connection conn, String table, String column) throws Exception {
        String sql = "SELECT COUNT(*) FROM information_schema.columns " +
                "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private boolean tableExists(Connection conn, String table) throws Exception {
        String sql = "SELECT COUNT(*) FROM information_schema.tables " +
                "WHERE table_schema = DATABASE() AND table_name = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private boolean indexExists(Connection conn, String table, String index) throws Exception {
        String sql = "SELECT COUNT(*) FROM information_schema.statistics " +
                "WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, table);
            ps.setString(2, index);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }
}
