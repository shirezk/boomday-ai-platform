package com.marketing.generator;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.entity.SysPointsLog;
import com.marketing.generator.entity.SysUser;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.mapper.SysPointsLogMapper;
import com.marketing.generator.mapper.SysUserMapper;
import com.marketing.generator.service.impl.PointsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointsServiceTest {

    @Mock
    private SysPointsLogMapper sysPointsLogMapper;
    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private SysLlmModelMapper sysLlmModelMapper;
    @Mock
    private MembershipMapper membershipMapper;
    @Mock
    private com.marketing.generator.service.NotificationService notificationService;

    private PointsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PointsServiceImpl(sysPointsLogMapper, sysUserMapper, sysLlmModelMapper,
                membershipMapper, notificationService);
    }

    @Test
    void deduct_appliesMembershipDiscount() {
        SysUser user = new SysUser();
        user.setId(10L);
        user.setPoints(500);
        user.setMembershipLevel(2);
        Membership membership = new Membership();
        membership.setLevel(2);
        membership.setDiscount(0.8);
        when(sysUserMapper.selectById(10L)).thenReturn(user);
        when(membershipMapper.selectOne(any())).thenReturn(membership);
        when(sysPointsLogMapper.deductPoints(10L, 80)).thenReturn(1);

        service.deduct(10L, 100, 7L, "deepseek", "生成内容");

        verify(sysPointsLogMapper).deductPoints(10L, 80);
        ArgumentCaptor<SysPointsLog> captor = ArgumentCaptor.forClass(SysPointsLog.class);
        verify(sysPointsLogMapper).insert(captor.capture());
        SysPointsLog log = captor.getValue();
        assertEquals(-80, log.getChangeAmount());
        assertEquals(100, log.getOriginalAmount());
        assertEquals(0, log.getDiscount().compareTo(new java.math.BigDecimal("0.8")));
        assertEquals(500, log.getBalanceAfter());
        assertEquals("consume", log.getType());
    }

    @Test
    void deduct_noMembershipChargesFullAmount() {
        SysUser user = new SysUser();
        user.setId(10L);
        user.setPoints(500);
        when(sysUserMapper.selectById(10L)).thenReturn(user);
        when(sysPointsLogMapper.deductPoints(10L, 100)).thenReturn(1);

        service.deduct(10L, 100, 7L, "deepseek", "生成内容");

        verify(sysPointsLogMapper).deductPoints(10L, 100);
    }

    @Test
    void deduct_insufficientPointsThrows() {
        when(sysUserMapper.selectById(10L)).thenReturn(new SysUser());
        when(sysPointsLogMapper.deductPoints(10L, 100)).thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.deduct(10L, 100, 7L, "deepseek", "生成内容"));

        assertEquals(403, ex.getCode());
        verify(sysPointsLogMapper, never()).insert(any(SysPointsLog.class));
    }

    @Test
    void recharge_updatesBalanceAndWritesLog() {
        SysUser user = new SysUser();
        user.setId(10L);
        user.setPoints(20);
        when(sysUserMapper.selectById(10L)).thenReturn(user);

        service.recharge(10L, 100, "充值", 1L, "order");

        ArgumentCaptor<SysPointsLog> captor = ArgumentCaptor.forClass(SysPointsLog.class);
        verify(sysPointsLogMapper).insert(captor.capture());
        assertEquals(100, captor.getValue().getChangeAmount());
        assertEquals(120, captor.getValue().getBalanceAfter());
        assertEquals("recharge", captor.getValue().getType());
        verify(sysUserMapper).update(eq(null), any());
    }

    @Test
    void recharge_unknownUserThrows() {
        when(sysUserMapper.selectById(anyLong())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.recharge(99L, 100, "充值"));

        assertEquals(404, ex.getCode());
        verify(sysUserMapper, never()).update(eq(null), any());
    }

    @Test
    void getBalance_nullPointsReturnsZero() {
        SysUser user = new SysUser();
        user.setPoints(null);
        when(sysUserMapper.selectById(10L)).thenReturn(user);

        assertEquals(0, service.getBalance(10L));
        when(sysUserMapper.selectById(11L)).thenReturn(null);
        assertEquals(0, service.getBalance(11L));
    }
}
