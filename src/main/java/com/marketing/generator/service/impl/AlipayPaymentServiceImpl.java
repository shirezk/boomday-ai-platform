package com.marketing.generator.service.impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.internal.util.AlipaySignature;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.Membership;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.mapper.MembershipMapper;
import com.marketing.generator.payment.AlipayClientFactory;
import com.marketing.generator.service.AlipayPaymentService;
import com.marketing.generator.service.CreditRechargeService;
import com.marketing.generator.service.MembershipService;
import com.marketing.generator.service.PaymentConfigService;
import com.marketing.generator.service.SubscriptionBillingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@Service
public class AlipayPaymentServiceImpl implements AlipayPaymentService {

    private final AlipayClientFactory alipayClientFactory;
    private final PaymentConfigService paymentConfigService;
    private final CreditOrderMapper creditOrderMapper;
    private final MembershipMapper membershipMapper;
    private final MembershipService membershipService;
    private final CreditRechargeService creditRechargeService;
    private final SubscriptionBillingService subscriptionBillingService;

    public AlipayPaymentServiceImpl(AlipayClientFactory alipayClientFactory,
                                    PaymentConfigService paymentConfigService,
                                    CreditOrderMapper creditOrderMapper,
                                    MembershipMapper membershipMapper,
                                    MembershipService membershipService,
                                    CreditRechargeService creditRechargeService,
                                    SubscriptionBillingService subscriptionBillingService) {
        this.alipayClientFactory = alipayClientFactory;
        this.paymentConfigService = paymentConfigService;
        this.creditOrderMapper = creditOrderMapper;
        this.membershipMapper = membershipMapper;
        this.membershipService = membershipService;
        this.creditRechargeService = creditRechargeService;
        this.subscriptionBillingService = subscriptionBillingService;
    }

    @Override
    public String createPagePay(Long orderId) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!userId.equals(order.getUserId())) {
            throw new BusinessException(403, "无权操作该订单");
        }
        if (!"pending".equals(order.getStatus())) {
            throw new BusinessException(400, "订单状态不允许支付: " + order.getStatus());
        }

        String appId = paymentConfigService.get("alipay_app_id");
        String privateKey = paymentConfigService.get("alipay_app_private_key");
        String publicKey = paymentConfigService.get("alipay_public_key");
        String gateway = paymentConfigService.get("alipay_gateway");
        String signType = paymentConfigService.get("alipay_sign_type");
        if (!StringUtils.hasText(appId)
                || !StringUtils.hasText(privateKey)
                || !StringUtils.hasText(publicKey)
                || !StringUtils.hasText(gateway)) {
            throw new BusinessException(500, "支付宝配置不完整");
        }
        if (!StringUtils.hasText(signType)) {
            signType = "RSA2";
        }

        String notifyUrl = paymentConfigService.get("alipay_notify_url");
        String returnUrl = paymentConfigService.get("alipay_return_url");

        JSONObject bizContent = new JSONObject();
        bizContent.set("out_trade_no", order.getOrderNo());
        bizContent.set("total_amount", String.valueOf(order.getAmount()));
        bizContent.set("subject", buildSubject(order));
        bizContent.set("product_code", "FAST_INSTANT_TRADE_PAY");

        AlipayClient alipayClient = alipayClientFactory.getAlipayClient();
        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        if (StringUtils.hasText(notifyUrl)) {
            request.setNotifyUrl(notifyUrl);
        }
        if (StringUtils.hasText(returnUrl)) {
            request.setReturnUrl(returnUrl);
        }
        request.setBizContent(bizContent.toString());

        String form;
        try {
            form = alipayClient.pageExecute(request).getBody();
        } catch (AlipayApiException e) {
            log.error("支付宝下单失败: orderNo={}, msg={}", order.getOrderNo(), e.getErrMsg(), e);
            throw new BusinessException(500, "支付宝下单失败: " + e.getErrMsg());
        }

        order.setPayMethod("alipay");
        order.setUpdateTime(LocalDateTime.now());
        creditOrderMapper.updateById(order);

        log.info("支付宝下单成功: orderId={}, orderNo={}, amount={}", orderId, order.getOrderNo(), order.getAmount());
        return form;
    }

    private String buildSubject(CreditOrder order) {
        String planType = order.getPlanType();
        StringBuilder sb = new StringBuilder("MarketingGen");
        if ("membership".equals(planType)) {
            sb.append("会员升级 - ");
            String planName = order.getPlanName();
            if (planName != null) {
                sb.append(planName);
            }
            if (order.getPlanId() != null) {
                Membership plan = membershipMapper.selectById(order.getPlanId());
                if (plan != null) {
                    sb.append(" | ");
                    if (plan.getMonthlyCredits() != null && plan.getMonthlyCredits() > 0) {
                        sb.append(plan.getMonthlyCredits()).append("积分/月 ");
                    }
                    if (plan.getDiscount() != null && plan.getDiscount() > 0 && plan.getDiscount() < 1) {
                        int zhe = (int) Math.round(plan.getDiscount() * 10);
                        sb.append(zhe).append("折 ");
                    }
                    if (order.getExpireAt() != null) {
                        sb.append("| 至").append(order.getExpireAt().toLocalDate());
                    }
                }
            }
        } else if ("recharge".equals(planType)) {
            sb.append("积分充值 - ");
            if (order.getCredits() != null && order.getCredits() > 0) {
                sb.append(order.getCredits()).append("积分");
            }
            sb.append(" | 永久有效");
        } else {
            if (order.getPlanName() != null) {
                sb.append(" - ").append(order.getPlanName());
            }
        }
        String result = sb.toString();
        if (result.length() > 256) {
            result = result.substring(0, 256);
        }
        return result;
    }

    @Override
    public String handleNotify(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "fail";
        }
        String publicKey = paymentConfigService.get("alipay_public_key");
        String signType = paymentConfigService.get("alipay_sign_type");
        if (!StringUtils.hasText(signType)) {
            signType = "RSA2";
        }
        try {
            boolean signVerified = AlipaySignature.rsaCheckV1(params, publicKey, "UTF-8", signType);
            if (!signVerified) {
                log.warn("支付宝异步通知验签失败: params={}", params);
                return "fail";
            }
        } catch (AlipayApiException e) {
            log.error("支付宝异步通知验签异常: msg={}", e.getErrMsg(), e);
            return "fail";
        }

        String tradeStatus = params.get("trade_status");
        if (!"TRADE_SUCCESS".equals(tradeStatus) && !"TRADE_FINISHED".equals(tradeStatus)) {
            return "success";
        }

        String outTradeNo = params.get("out_trade_no");
        if (!StringUtils.hasText(outTradeNo)) {
            return "fail";
        }
        CreditOrder order = creditOrderMapper.selectOne(
                new LambdaQueryWrapper<CreditOrder>()
                        .eq(CreditOrder::getOrderNo, outTradeNo)
                        .last("LIMIT 1"));
        if (order == null) {
            log.warn("支付宝异步通知订单不存在: outTradeNo={}", outTradeNo);
            return "fail";
        }
        if ("paid".equals(order.getStatus())) {
            log.info("支付宝异步通知订单已支付,幂等返回success: orderNo={}", outTradeNo);
            return "success";
        }
        if (!"pending".equals(order.getStatus())) {
            log.warn("支付宝异步通知订单状态非pending: orderNo={}, status={}", outTradeNo, order.getStatus());
            return "success";
        }

        if ("membership".equals(order.getPlanType())) {
            membershipService.payMembershipOrder(order.getId());
        } else if ("subscription".equals(order.getPlanType())) {
            // 空间订阅订单必须走订阅服务，否则只会被当作积分充值处理
            subscriptionBillingService.payOrder(order.getId(), order.getUserId());
        } else {
            creditRechargeService.payOrder(order.getId());
        }
        log.info("支付宝异步通知处理成功: orderNo={}, tradeNo={}", outTradeNo, params.get("trade_no"));
        return "success";
    }
}
