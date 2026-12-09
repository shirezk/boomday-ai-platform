package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.service.UserOrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
public class UserOrderServiceImpl implements UserOrderService {

    private final CreditOrderMapper creditOrderMapper;

    public UserOrderServiceImpl(CreditOrderMapper creditOrderMapper) {
        this.creditOrderMapper = creditOrderMapper;
    }

    @Override
    public Page<CreditOrder> listUserOrders(Long userId, int page, int size, String status) {
        autoCancelExpiredPendingOrders(userId);
        Page<CreditOrder> p = new Page<>(page, size);
        LambdaQueryWrapper<CreditOrder> wrapper = new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getUserId, userId)
                .orderByDesc(CreditOrder::getId);
        if (status != null && !status.isBlank()) {
            wrapper.eq(CreditOrder::getStatus, status);
        }
        return creditOrderMapper.selectPage(p, wrapper);
    }

    @Override
    public void cancelOrder(Long userId, Long orderId) {
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException(403, "无权操作该订单");
        }
        if (!"pending".equals(order.getStatus())) {
            throw new BusinessException(400, "订单状态不允许取消: " + order.getStatus());
        }
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        Long todayCancelled = creditOrderMapper.selectCount(new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getUserId, userId)
                .eq(CreditOrder::getStatus, "cancelled")
                .ge(CreditOrder::getCreateTime, todayStart));
        if (todayCancelled != null && todayCancelled >= 8) {
            throw new BusinessException(400, "今日取消次数已达上限(8次)，请明日再试");
        }
        order.setStatus("cancelled");
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.updateById(order);
        log.info("用户{}取消订单: orderId={}", userId, orderId);
    }

    @Override
    public int countPendingOrders(Long userId) {
        Long count = creditOrderMapper.selectCount(new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getUserId, userId)
                .eq(CreditOrder::getStatus, "pending"));
        return count == null ? 0 : count.intValue();
    }

    @Override
    public void validateCanCreateOrder(Long userId) {
        // 先清理过期待支付订单，再校验是否仍有有效待支付订单
        cleanupExpiredPendingOrders(userId);
        if (countPendingOrders(userId) >= 1) {
            throw new BusinessException(400, "您有1笔待支付订单，请先取消或完成支付后再下单");
        }
    }

    @Override
    public void cleanupExpiredPendingOrders(Long userId) {
        if (userId == null) {
            return;
        }
        autoCancelExpiredPendingOrders(userId);
    }

    private void autoCancelExpiredPendingOrders(Long userId) {
        LocalDateTime expireThreshold = LocalDateTime.now().minusHours(24);
        List<CreditOrder> expiredOrders = creditOrderMapper.selectList(new LambdaQueryWrapper<CreditOrder>()
                .eq(CreditOrder::getUserId, userId)
                .eq(CreditOrder::getStatus, "pending")
                .lt(CreditOrder::getCreateTime, expireThreshold));
        for (CreditOrder order : expiredOrders) {
            order.setStatus("cancelled");
            order.setUpdateTime(LocalDateTime.now());
            creditOrderMapper.updateById(order);
            log.info("用户{}订单超时未支付自动取消: orderId={}", userId, order.getId());
        }
    }
}
