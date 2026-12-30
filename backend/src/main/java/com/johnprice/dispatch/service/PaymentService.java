package com.johnprice.dispatch.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.johnprice.dispatch.adapter.MockPaymentGateway;
import com.johnprice.dispatch.adapter.PaymentGateway;
import com.johnprice.dispatch.common.BusinessException;
import com.johnprice.dispatch.domain.PaymentTransaction;
import com.johnprice.dispatch.domain.Role;
import com.johnprice.dispatch.domain.ServiceOrder;
import com.johnprice.dispatch.mapper.PaymentTransactionMapper;
import com.johnprice.dispatch.mapper.ServiceOrderMapper;
import com.johnprice.dispatch.security.CurrentUser;
import com.johnprice.dispatch.security.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Payment lifecycle on top of {@link PaymentGateway}:
 * create (idempotent per unpaid order) -> channel callback (signature
 * verified, idempotent by out_trade_no) -> order payment snapshot ->
 * reconciliation fields for channel statements.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentGateway gateway;
    private final PaymentTransactionMapper paymentMapper;
    private final ServiceOrderMapper orderMapper;
    private final OrderService orderService;
    private final AuditService auditService;

    public PaymentService(PaymentGateway gateway, PaymentTransactionMapper paymentMapper,
                          ServiceOrderMapper orderMapper, OrderService orderService,
                          AuditService auditService) {
        this.gateway = gateway;
        this.paymentMapper = paymentMapper;
        this.orderMapper = orderMapper;
        this.orderService = orderService;
        this.auditService = auditService;
    }

    public record CreatePaymentResult(PaymentTransaction transaction,
                                      Map<String, String> channelParams) {
    }

    @Transactional
    public CreatePaymentResult createForOrder(long orderId, CurrentUser operator) {
        ServiceOrder order = orderService.getVisible(orderId, operator);
        if (operator.role() == Role.CUSTOMER && order.getCustomerId() != operator.userId()) {
            throw BusinessException.forbidden("only the ordering customer can pay");
        }
        if ("PAID".equals(order.getPaymentStatus())) {
            throw BusinessException.conflict("order is already paid");
        }
        // Reuse an open transaction so double-clicks do not create duplicates.
        PaymentTransaction open = paymentMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getOrderId, orderId)
                .eq(PaymentTransaction::getStatus, "CREATED")
                .last("LIMIT 1"));
        if (open != null) {
            return new CreatePaymentResult(open, gateway.createPayment(
                    open.getOutTradeNo(), open.getAmount(), order.getServiceName()));
        }
        PaymentTransaction tx = new PaymentTransaction();
        tx.setTenantId(order.getTenantId());
        tx.setOrderId(order.getId());
        tx.setOrderNo(order.getOrderNo());
        tx.setChannel(gateway.channel());
        tx.setOutTradeNo("PAY" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        tx.setAmount(order.getTotalAmount());
        tx.setStatus("CREATED");
        tx.setReconcileStatus("UNCHECKED");
        paymentMapper.insert(tx);
        auditService.record(order.getTenantId(), operator.userId(), operator.role().name(),
                "PAYMENT_CREATE", "PAYMENT", tx.getOutTradeNo(),
                "amount=" + tx.getAmount() + " channel=" + tx.getChannel(), null);
        return new CreatePaymentResult(tx, gateway.createPayment(
                tx.getOutTradeNo(), tx.getAmount(), order.getServiceName()));
    }

    public List<PaymentTransaction> listForOrder(long orderId, CurrentUser operator) {
        orderService.getVisible(orderId, operator);
        return paymentMapper.selectList(new LambdaQueryWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getOrderId, orderId)
                .orderByDesc(PaymentTransaction::getId));
    }

    /**
     * Channel callback entry point. Signature verification happens in the
     * gateway; state transitions are idempotent: a repeated success callback
     * for an already-PAID transaction is acknowledged without side effects.
     */
    @Transactional
    public PaymentTransaction handleCallback(Map<String, String> params, String clientIp) {
        PaymentGateway.CallbackResult result;
        try {
            result = gateway.verifyCallback(params);
        } catch (IllegalArgumentException e) {
            auditService.record(null, null, null, "PAYMENT_CALLBACK_REJECTED", "PAYMENT",
                    params.getOrDefault("outTradeNo", "?"), e.getMessage(), clientIp);
            throw BusinessException.forbidden("invalid payment callback: " + e.getMessage());
        }
        Long previous = TenantContext.get();
        try {
            // Callback has no JWT: resolve the transaction unscoped, then
            // work inside its tenant.
            TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
            PaymentTransaction tx = paymentMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                    .eq(PaymentTransaction::getOutTradeNo, result.outTradeNo())
                    .last("LIMIT 1"));
            if (tx == null) {
                throw BusinessException.notFound("payment transaction not found");
            }
            if (tx.getAmount().compareTo(result.amount()) != 0) {
                tx.setReconcileStatus("MISMATCH");
                paymentMapper.updateById(tx);
                auditService.record(tx.getTenantId(), null, null, "PAYMENT_CALLBACK_MISMATCH",
                        "PAYMENT", tx.getOutTradeNo(),
                        "expected=" + tx.getAmount() + " callback=" + result.amount(), clientIp);
                throw BusinessException.conflict("callback amount does not match transaction");
            }
            if ("PAID".equals(tx.getStatus()) && result.success()) {
                log.info("duplicate payment callback ignored outTradeNo={}", tx.getOutTradeNo());
                return tx;
            }
            tx.setChannelTradeNo(result.channelTradeNo());
            tx.setCallbackDigest(digest(params));
            tx.setUpdatedAt(LocalDateTime.now());
            if (result.success()) {
                tx.setStatus("PAID");
                tx.setPaidAt(LocalDateTime.now());
                paymentMapper.updateById(tx);
                ServiceOrder order = orderMapper.selectById(tx.getOrderId());
                if (order != null && !"PAID".equals(order.getPaymentStatus())) {
                    order.setPaymentStatus("PAID");
                    order.setPaidAmount(tx.getAmount());
                    order.setPaymentChannel(tx.getChannel());
                    order.setPaidAt(tx.getPaidAt());
                    orderMapper.updateById(order);
                }
            } else {
                tx.setStatus("FAILED");
                paymentMapper.updateById(tx);
            }
            auditService.record(tx.getTenantId(), null, null, "PAYMENT_CALLBACK",
                    "PAYMENT", tx.getOutTradeNo(),
                    "status=" + tx.getStatus() + " channelTradeNo=" + result.channelTradeNo(),
                    clientIp);
            return tx;
        } finally {
            TenantContext.set(previous);
        }
    }

    /**
     * Demo-only shortcut: simulates the channel notifying us after the
     * customer "paid" in the mock checkout. Goes through the exact same
     * signed-callback path as a real channel would.
     */
    @Transactional
    public PaymentTransaction simulateMockPay(String outTradeNo, CurrentUser operator) {
        if (!(gateway instanceof MockPaymentGateway mock)) {
            throw BusinessException.notFound("mock payment is not enabled");
        }
        PaymentTransaction tx = paymentMapper.selectOne(new LambdaQueryWrapper<PaymentTransaction>()
                .eq(PaymentTransaction::getOutTradeNo, outTradeNo)
                .last("LIMIT 1"));
        if (tx == null) {
            throw BusinessException.notFound("payment transaction not found");
        }
        orderService.getVisible(tx.getOrderId(), operator);
        Map<String, String> callback = mock.buildCallback(
                outTradeNo, "MOCK-" + outTradeNo, tx.getAmount(), true);
        return handleCallback(callback, null);
    }

    private String digest(Map<String, String> params) {
        try {
            StringBuilder sb = new StringBuilder();
            new TreeMap<>(params).forEach((k, v) -> sb.append(k).append('=').append(v).append('&'));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }
}
