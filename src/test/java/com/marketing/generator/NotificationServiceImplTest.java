package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.NotificationPageQuery;
import com.marketing.generator.dto.NotificationPreferenceVO;
import com.marketing.generator.dto.UserNotificationVO;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.entity.UserNotification;
import com.marketing.generator.entity.UserNotificationPreference;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.mapper.UserNotificationMapper;
import com.marketing.generator.mapper.UserNotificationPreferenceMapper;
import com.marketing.generator.service.MailService;
import com.marketing.generator.service.impl.NotificationServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceImplTest {

    @Mock
    private UserNotificationMapper notificationMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private MailService mailService;
    @Mock
    private UserNotificationPreferenceMapper preferenceMapper;

    private NotificationServiceImpl service;

    @BeforeAll
    static void initTableInfo() {
        MybatisConfiguration cfg = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(cfg, "");
        assistant.setCurrentNamespace("test");
        TableInfoHelper.initTableInfo(assistant, UserNotification.class);
        TableInfoHelper.initTableInfo(assistant, UserNotificationPreference.class);
    }

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(notificationMapper, sysUserMapper, mailService, preferenceMapper);
    }

    private UserNotificationPreference preference(String eventType, int inApp, int email) {
        UserNotificationPreference p = new UserNotificationPreference();
        p.setEventType(eventType);
        p.setInAppEnabled(inApp);
        p.setEmailEnabled(email);
        return p;
    }

    private SysUser userWithEmail(String email) {
        SysUser u = new SysUser();
        u.setEmail(email);
        return u;
    }

    @Test
    void notify_insertsAndSendsEmailWhenUserHasEmail() {
        when(sysUserMapper.selectById(7L)).thenReturn(userWithEmail("a@b.com"));

        service.notify(7L, "generate", "视频完成", "正文", true);

        verify(notificationMapper, times(1)).insert(any(UserNotification.class));
        verify(mailService, times(1))
                .sendNotificationEmail(eq("a@b.com"), eq("视频完成"), eq("正文"));
    }

    @Test
    void notify_skipsEmailWhenSendEmailFalse() {
        service.notify(7L, "generate", "t", "c", false);

        verify(notificationMapper, times(1)).insert(any(UserNotification.class));
        verify(sysUserMapper, never()).selectById(anyLong());
        verify(mailService, never()).sendNotificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void notify_emailFailureDoesNotAbort() {
        when(sysUserMapper.selectById(7L)).thenReturn(userWithEmail("a@b.com"));
        doThrow(new RuntimeException("smtp down"))
                .when(mailService).sendNotificationEmail(anyString(), anyString(), anyString());

        // 邮件异常被吞掉，不抛出
        service.notify(7L, "generate", "t", "c", true);

        verify(notificationMapper, times(1)).insert(any(UserNotification.class));
    }

    @Test
    void notify_noEmailNoSend() {
        when(sysUserMapper.selectById(7L)).thenReturn(userWithEmail(""));
        service.notify(7L, "generate", "t", "c", true);
        verify(mailService, never()).sendNotificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void notify_nullUserIsNoop() {
        service.notify(null, "system", "t", "c", true);
        verify(notificationMapper, never()).insert(any());
    }

    @Test
    void pageMy_mapsRecordsToVo() {
        UserNotification n1 = new UserNotification();
        n1.setId(1L);
        n1.setUserId(7L);
        n1.setTitle("t1");
        UserNotification n2 = new UserNotification();
        n2.setId(2L);
        n2.setUserId(7L);
        n2.setTitle("t2");
        Page<UserNotification> page = new Page<>(1, 20, 2);
        page.setRecords(List.of(n1, n2));
        when(notificationMapper.selectPage(any(Page.class), any())).thenReturn(page);

        Page<UserNotificationVO> result = service.pageMy(new NotificationPageQuery(), 7L);

        assertEquals(2, result.getRecords().size());
        assertEquals("t1", result.getRecords().get(0).getTitle());
        assertEquals(2L, result.getTotal());
    }

    @Test
    void markRead_rejectsOtherUser() {
        UserNotification n = new UserNotification();
        n.setId(1L);
        n.setUserId(9L);
        when(notificationMapper.selectById(1L)).thenReturn(n);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.markRead(1L, 7L));
        assertEquals(403, ex.getCode());
        verify(notificationMapper, never()).updateById(any());
    }

    @Test
    void markRead_notFoundThrows404() {
        when(notificationMapper.selectById(1L)).thenReturn(null);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.markRead(1L, 7L));
        assertEquals(404, ex.getCode());
    }

    @Test
    void markRead_successUpdates() {
        UserNotification n = new UserNotification();
        n.setId(1L);
        n.setUserId(7L);
        n.setIsRead(0);
        when(notificationMapper.selectById(1L)).thenReturn(n);

        service.markRead(1L, 7L);

        verify(notificationMapper, times(1)).updateById(any(UserNotification.class));
    }

    @Test
    void countUnread_returnsCount() {
        when(notificationMapper.selectCount(any())).thenReturn(3L);
        assertEquals(3L, service.countUnread(7L));
    }

    @Test
    void notify_skipsPersistWhenInAppDisabledByPreference() {
        when(preferenceMapper.selectOne(any())).thenReturn(preference("generate", 0, 1));

        service.notify(7L, "generate", "视频完成", "正文", true);

        verify(notificationMapper, never()).insert(any(UserNotification.class));
        verify(mailService, never()).sendNotificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void notify_skipsEmailWhenEmailDisabledByPreference() {
        when(preferenceMapper.selectOne(any())).thenReturn(preference("generate", 1, 0));
        when(sysUserMapper.selectById(7L)).thenReturn(userWithEmail("a@b.com"));

        service.notify(7L, "generate", "视频完成", "正文", true);

        verify(notificationMapper, times(1)).insert(any(UserNotification.class));
        verify(sysUserMapper, never()).selectById(anyLong());
        verify(mailService, never()).sendNotificationEmail(anyString(), anyString(), anyString());
    }

    @Test
    void notify_keepsBehaviorWhenNoPreference() {
        when(preferenceMapper.selectOne(any())).thenReturn(null);
        when(sysUserMapper.selectById(7L)).thenReturn(userWithEmail("a@b.com"));

        service.notify(7L, "generate", "视频完成", "正文", true);

        verify(notificationMapper, times(1)).insert(any(UserNotification.class));
        verify(mailService, times(1))
                .sendNotificationEmail(eq("a@b.com"), eq("视频完成"), eq("正文"));
    }

    @Test
    void listPreferences_returnsDefaultsWhenNoRecords() {
        when(preferenceMapper.selectList(any())).thenReturn(null);

        List<NotificationPreferenceVO> prefs = service.listPreferences(7L);

        assertEquals(9, prefs.size());
        assertEquals("task", prefs.get(0).getEventType());
        assertEquals(1, prefs.get(0).getInAppEnabled());
        assertEquals(1, prefs.get(0).getEmailEnabled());
    }

    @Test
    void listPreferences_mergesStoredValues() {
        when(preferenceMapper.selectList(any()))
                .thenReturn(List.of(preference("generate", 0, 1)));

        List<NotificationPreferenceVO> prefs = service.listPreferences(7L);

        NotificationPreferenceVO generate = prefs.stream()
                .filter(p -> "generate".equals(p.getEventType()))
                .findFirst()
                .orElseThrow();
        assertEquals(0, generate.getInAppEnabled());
        assertEquals(1, generate.getEmailEnabled());
        assertEquals(9, prefs.size());
    }

    @Test
    void savePreferences_insertsWhenMissing() {
        when(preferenceMapper.selectOne(any())).thenReturn(null);
        NotificationPreferenceVO p1 = new NotificationPreferenceVO();
        p1.setEventType("task");
        p1.setInAppEnabled(0);
        p1.setEmailEnabled(1);
        NotificationPreferenceVO p2 = new NotificationPreferenceVO();
        p2.setEventType("budget");
        p2.setInAppEnabled(1);
        p2.setEmailEnabled(0);

        service.savePreferences(7L, List.of(p1, p2));

        verify(preferenceMapper, times(2)).insert(any(UserNotificationPreference.class));
        verify(preferenceMapper, never()).updateById(any());
    }

    @Test
    void savePreferences_updatesExisting() {
        UserNotificationPreference existing = preference("generate", 1, 1);
        when(preferenceMapper.selectOne(any())).thenReturn(existing);
        NotificationPreferenceVO p = new NotificationPreferenceVO();
        p.setEventType("generate");
        p.setInAppEnabled(0);
        p.setEmailEnabled(0);

        service.savePreferences(7L, List.of(p));

        verify(preferenceMapper, times(1)).updateById(existing);
        verify(preferenceMapper, never()).insert(any(UserNotificationPreference.class));
        assertEquals(0, existing.getInAppEnabled());
        assertEquals(0, existing.getEmailEnabled());
    }
}
