package com.marketing.generator.service;

import com.marketing.generator.dto.InvoiceRequestDTO;
import com.marketing.generator.dto.SubscriptionOrderRequest;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.InvoiceRequest;
import com.marketing.generator.entity.Plan;
import com.marketing.generator.entity.Subscription;

import java.util.List;

/**
 * B6 订阅购买 / 续费 / 席位增购与发票申请。
 * 与既有积分/会员支付回调相互独立：仅由新接口触发，不修改旧回调分支。
 */
public interface SubscriptionBillingService {

    List<Plan> listPlans();

    Subscription current(Long workspaceId, Long userId);

    CreditOrder createOrder(Long userId, SubscriptionOrderRequest request);

    CreditOrder payOrder(Long orderId, Long userId);

    List<CreditOrder> listOrders(Long workspaceId, Long userId);

    InvoiceRequest submitInvoice(Long userId, InvoiceRequestDTO dto);

    List<InvoiceRequest> listInvoices(Long workspaceId, Long userId);
}
