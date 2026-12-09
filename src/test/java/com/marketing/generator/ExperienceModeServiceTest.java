package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.ExperienceUsage;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.ExperienceUsageMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.SysConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExperienceModeServiceTest {

    @Mock
    private SysConfigService sysConfigService;
    @Mock
    private ExperienceUsageMapper experienceUsageMapper;
    @Mock
    private SysUserMapper sysUserMapper;

    private ExperienceModeService service;

    @BeforeEach
    void setUp() {
        service = new ExperienceModeService(sysConfigService, experienceUsageMapper, sysUserMapper);
        when(sysConfigService.getString(eq("runMode"), anyString())).thenReturn("experience");
        when(sysConfigService.getInt(eq("experienceTextDailyLimit"), anyInt())).thenReturn(30);
        when(sysConfigService.getInt(eq("experienceImageDailyLimit"), anyInt())).thenReturn(10);
        when(sysConfigService.getInt(eq("experienceVideoDailyLimit"), anyInt())).thenReturn(3);
    }

    @Test
    void isExperienceMode_defaultsToExperience() {
        assertTrue(service.isExperienceMode());
    }

    @Test
    void isExperienceMode_productionReturnsFalse() {
        when(sysConfigService.getString(eq("runMode"), anyString())).thenReturn("production");
        assertFalse(service.isExperienceMode());
    }

    @Test
    void assertSimulatedPayAllowed_experiencePasses() {
        assertDoesNotThrow(() -> service.assertSimulatedPayAllowed());
    }

    @Test
    void assertSimulatedPayAllowed_productionThrows403() {
        when(sysConfigService.getString(eq("runMode"), anyString())).thenReturn("production");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.assertSimulatedPayAllowed());
        assertEquals(403, ex.getCode());
    }

    @Test
    void checkAndCount_productionSkips() {
        when(sysConfigService.getString(eq("runMode"), anyString())).thenReturn("production");

        service.checkAndCount(1L, ExperienceModeService.CATEGORY_VIDEO);

        verify(experienceUsageMapper, never()).increment(any(), any(), anyString());
    }

    @Test
    void checkAndCount_underLimitIncrements() {
        when(experienceUsageMapper.selectOne(any())).thenReturn(null);

        service.checkAndCount(1L, ExperienceModeService.CATEGORY_IMAGE);

        verify(experienceUsageMapper).increment(eq(1L), any(), eq(ExperienceModeService.CATEGORY_IMAGE));
    }

    @Test
    void checkAndCount_atLimitThrows429() {
        ExperienceUsage usage = new ExperienceUsage();
        usage.setUsedCount(3);
        when(experienceUsageMapper.selectOne(any())).thenReturn(usage);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.checkAndCount(1L, ExperienceModeService.CATEGORY_VIDEO));

        assertEquals(429, ex.getCode());
        assertTrue(ex.getMessage().contains("视频"));
        verify(experienceUsageMapper, never()).increment(any(), any(), anyString());
    }

    @Test
    void checkAndCount_userMarkedUnlimitedSkipsQuota() {
        SysUser user = new SysUser();
        user.setExperienceUnlimited(1);
        when(sysUserMapper.selectById(1L)).thenReturn(user);

        service.checkAndCount(1L, ExperienceModeService.CATEGORY_VIDEO);

        verify(experienceUsageMapper, never()).selectOne(any());
        verify(experienceUsageMapper, never()).increment(any(), any(), anyString());
    }

    @Test
    void status_marksUserUnlimited() {
        SysUser user = new SysUser();
        user.setExperienceUnlimited(1);
        when(sysUserMapper.selectById(1L)).thenReturn(user);

        Map<String, Object> status = service.status(1L);

        assertEquals(Boolean.TRUE, status.get("unlimited"));
    }

    @Test
    void checkAndCount_zeroLimitMeansUnlimited() {
        when(sysConfigService.getInt(eq("experienceVideoDailyLimit"), anyInt())).thenReturn(0);

        service.checkAndCount(1L, ExperienceModeService.CATEGORY_VIDEO);

        verify(experienceUsageMapper, never()).increment(any(), any(), anyString());
    }

    @Test
    void status_returnsModeLimitsAndUsage() {
        ExperienceUsage usage = new ExperienceUsage();
        usage.setCategory(ExperienceModeService.CATEGORY_IMAGE);
        usage.setUsedCount(2);
        when(experienceUsageMapper.selectList(any())).thenReturn(List.of(usage));

        Map<String, Object> status = service.status(1L);

        assertEquals("experience", status.get("mode"));
        assertEquals(Boolean.TRUE, status.get("experience"));
        @SuppressWarnings("unchecked")
        Map<String, Integer> limits = (Map<String, Integer>) status.get("limits");
        assertEquals(10, limits.get(ExperienceModeService.CATEGORY_IMAGE));
        @SuppressWarnings("unchecked")
        Map<String, Integer> usageMap = (Map<String, Integer>) status.get("usage");
        assertEquals(2, usageMap.get(ExperienceModeService.CATEGORY_IMAGE));
        assertEquals(0, usageMap.get(ExperienceModeService.CATEGORY_VIDEO));
    }
}
