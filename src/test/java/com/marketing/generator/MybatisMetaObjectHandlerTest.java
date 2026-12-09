package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.config.MybatisMetaObjectHandler;
import com.marketing.generator.entity.ContentAttributionEvent;
import com.marketing.generator.entity.InvoiceRequest;
import com.marketing.generator.entity.UserNotification;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 验证 MyBatis-Plus 时间字段自动填充（修复 fill 字段以 null 写入 NOT NULL 列的问题）。
 */
class MybatisMetaObjectHandlerTest {

    private final MybatisMetaObjectHandler handler = new MybatisMetaObjectHandler();

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, ContentAttributionEvent.class);
        TableInfoHelper.initTableInfo(assistant, UserNotification.class);
        TableInfoHelper.initTableInfo(assistant, InvoiceRequest.class);
    }

    @Test
    void insertFill_setsCreatedAtForAttributionEvent() {
        ContentAttributionEvent event = new ContentAttributionEvent();

        handler.insertFill(SystemMetaObject.forObject(event));

        assertNotNull(event.getCreatedAt());
    }

    @Test
    void insertFill_setsCreatedAtForNotification() {
        UserNotification notification = new UserNotification();

        handler.insertFill(SystemMetaObject.forObject(notification));

        assertNotNull(notification.getCreatedAt());
    }

    @Test
    void insertFill_doesNotOverrideManualValue() {
        ContentAttributionEvent event = new ContentAttributionEvent();
        LocalDateTime manual = LocalDateTime.of(2026, 1, 1, 8, 0);
        event.setCreatedAt(manual);

        handler.insertFill(SystemMetaObject.forObject(event));

        assertEquals(manual, event.getCreatedAt());
    }

    @Test
    void insertFill_setsUpdatedAtForInvoiceRequest() {
        InvoiceRequest request = new InvoiceRequest();

        handler.insertFill(SystemMetaObject.forObject(request));

        assertNotNull(request.getCreatedAt());
        assertNotNull(request.getUpdatedAt());
    }

    @Test
    void updateFill_setsUpdatedAt() {
        InvoiceRequest request = new InvoiceRequest();

        handler.updateFill(SystemMetaObject.forObject(request));

        assertNotNull(request.getUpdatedAt());
    }
}
