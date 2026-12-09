package com.marketing.generator.service;

import java.util.Map;

public interface AlipayPaymentService {

    String createPagePay(Long orderId);

    String handleNotify(Map<String, String> params);
}
