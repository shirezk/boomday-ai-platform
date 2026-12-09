package com.marketing.generator.controller.user;

import com.marketing.generator.common.Result;
import com.marketing.generator.common.SecurityUtil;
import com.marketing.generator.dto.InvoiceRequestDTO;
import com.marketing.generator.dto.SubscriptionOrderRequest;
import com.marketing.generator.entity.CreditOrder;
import com.marketing.generator.entity.InvoiceRequest;
import com.marketing.generator.entity.Plan;
import com.marketing.generator.entity.Subscription;
import com.marketing.generator.service.ExperienceModeService;
import com.marketing.generator.service.SubscriptionBillingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "B6 订阅与发票")
@SecurityRequirement(name = "Bearer JWT")
@RestController
@RequestMapping("/api/user/subscriptions")
public class SubscriptionBillingController {

    private final SubscriptionBillingService subscriptionBillingService;
    private final ExperienceModeService experienceModeService;

    public SubscriptionBillingController(SubscriptionBillingService subscriptionBillingService,
                                         ExperienceModeService experienceModeService) {
        this.subscriptionBillingService = subscriptionBillingService;
        this.experienceModeService = experienceModeService;
    }

    @Operation(summary = "套餐列表")
    @GetMapping("/plans")
    public Result<List<Plan>> plans() {
        return Result.success(subscriptionBillingService.listPlans());
    }

    @Operation(summary = "当前空间订阅")
    @GetMapping("/current")
    public Result<Subscription> current(@RequestParam Long workspaceId) {
        return Result.success(subscriptionBillingService.current(workspaceId, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "创建订阅订单", description = "subscribe 新购 / renew 续费 / seats 席位增购；支付走模拟支付")
    @PostMapping("/orders")
    public Result<CreditOrder> createOrder(@RequestBody @Valid SubscriptionOrderRequest request) {
        return Result.success(subscriptionBillingService.createOrder(SecurityUtil.currentUserId(), request));
    }

    @Operation(summary = "模拟支付订阅订单")
    @PostMapping("/orders/{id}/pay")
    public Result<CreditOrder> payOrder(@PathVariable Long id) {
        experienceModeService.assertSimulatedPayAllowed();
        return Result.success(subscriptionBillingService.payOrder(id, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "空间订阅订单列表")
    @GetMapping("/orders")
    public Result<List<CreditOrder>> orders(@RequestParam Long workspaceId) {
        return Result.success(subscriptionBillingService.listOrders(workspaceId, SecurityUtil.currentUserId()));
    }

    @Operation(summary = "提交发票申请", description = "只记录申请，不接税控开票")
    @PostMapping("/invoices")
    public Result<InvoiceRequest> submitInvoice(@RequestBody @Valid InvoiceRequestDTO dto) {
        return Result.success(subscriptionBillingService.submitInvoice(SecurityUtil.currentUserId(), dto));
    }

    @Operation(summary = "空间发票申请列表")
    @GetMapping("/invoices")
    public Result<List<InvoiceRequest>> invoices(@RequestParam Long workspaceId) {
        return Result.success(subscriptionBillingService.listInvoices(workspaceId, SecurityUtil.currentUserId()));
    }
}
