package com.marketing.generator.controller.user;

import com.marketing.generator.common.BusinessException;
import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.mapper.CreditOrderMapper;
import com.marketing.generator.service.AlipayPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "支付宝支付")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/alipay")
public class AlipayController {

    private final AlipayPaymentService alipayPaymentService;
    private final CreditOrderMapper creditOrderMapper;

    public AlipayController(AlipayPaymentService alipayPaymentService,
                            CreditOrderMapper creditOrderMapper) {
        this.alipayPaymentService = alipayPaymentService;
        this.creditOrderMapper = creditOrderMapper;
    }

    @Operation(summary = "创建支付宝电脑网站支付", description = "根据订单调用 alipay.trade.page.pay 生成支付表单HTML")
    @PostMapping("/create/{orderId}")
    public Result<Map<String, String>> createPay(@PathVariable Long orderId) {
        String payForm = alipayPaymentService.createPagePay(orderId);
        Map<String, String> data = new HashMap<>();
        data.put("payForm", payForm);
        return Result.success(data);
    }

    @Operation(summary = "支付宝异步通知", description = "支付宝服务器回调接口,无需JWT,在SecurityConfig放行")
    @PostMapping(value = "/notify", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> notify(HttpServletRequest request) {
        Map<String, String> params = new HashMap<>();
        request.getParameterMap().forEach((key, values) -> {
            if (values != null && values.length > 0) {
                params.put(key, values[0]);
            }
        });
        String result = alipayPaymentService.handleNotify(params);
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_PLAIN)
                .body(result);
    }

    @Operation(summary = "查询订单支付状态", description = "供前端轮询订单支付状态")
    @GetMapping("/status/{orderId}")
    public Result<Map<String, String>> status(@PathVariable Long orderId) {
        Long userId = SecurityUtil.currentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        CreditOrder order = creditOrderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(404, "订单不存在");
        }
        if (!userId.equals(order.getUserId())) {
            throw new BusinessException(403, "无权查看他人订单");
        }
        Map<String, String> data = new HashMap<>();
        data.put("status", order.getStatus());
        data.put("payMethod", order.getPayMethod());
        return Result.success(data);
    }
}
