package com.johnprice.dispatch.controller;

import com.johnprice.dispatch.common.ApiResponse;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** Creates (or reuses) a payment transaction for an order. */
    @PostMapping("/orders/{orderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<?> create(@PathVariable long orderId) {
        PaymentService.CreatePaymentResult result =
                paymentService.createForOrder(orderId, CurrentUser.require());
        return ApiResponse.ok(Map.of(
                "transaction", result.transaction(),
                "channelParams", result.channelParams()));
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<?> list(@PathVariable long orderId) {
        return ApiResponse.ok(paymentService.listForOrder(orderId, CurrentUser.require()));
    }

    /**
     * Channel callback (WeChat/Alipay/mock). Authenticated by gateway
     * signature verification, not by JWT; must stay idempotent because
     * channels retry until they see success.
     */
    @PostMapping("/callback/{channel}")
    public ApiResponse<?> callback(@PathVariable String channel,
                                   @RequestParam Map<String, String> params,
                                   HttpServletRequest http) {
        var tx = paymentService.handleCallback(params, AuthController.clientIp(http));
        return ApiResponse.ok(Map.of("outTradeNo", tx.getOutTradeNo(), "status", tx.getStatus()));
    }

    /** Demo checkout confirmation; only exists while the mock channel is active. */
    @PostMapping("/mock/{outTradeNo}/pay")
    @PreAuthorize("hasAnyRole('CUSTOMER','MERCHANT_ADMIN','PLATFORM_ADMIN')")
    public ApiResponse<?> mockPay(@PathVariable String outTradeNo) {
        var tx = paymentService.simulateMockPay(outTradeNo, CurrentUser.require());
        return ApiResponse.ok(Map.of("outTradeNo", tx.getOutTradeNo(), "status", tx.getStatus()));
    }
}
