package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.entity.CreditOrder;

public interface UserOrderService {

    Page<CreditOrder> listUserOrders(Long userId, int page, int size, String status);

    void cancelOrder(Long userId, Long orderId);

    int countPendingOrders(Long userId);

    void validateCanCreateOrder(Long userId);

    /**
     * 统一清理超过 24 小时未支付的待支付订单，避免过期订单占用下单名额。
     */
    void cleanupExpiredPendingOrders(Long userId);
}
