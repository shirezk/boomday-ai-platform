package com.marketing.generator.payment;

import com.alipay.api.AlipayClient;
import com.alipay.api.DefaultAlipayClient;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.service.PaymentConfigService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class AlipayClientFactory {

    private final PaymentConfigService paymentConfigService;

    public AlipayClientFactory(PaymentConfigService paymentConfigService) {
        this.paymentConfigService = paymentConfigService;
    }

    public AlipayClient getAlipayClient() {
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
        return new DefaultAlipayClient(gateway, appId, privateKey, "json",
                "UTF-8", publicKey, signType);
    }
}
