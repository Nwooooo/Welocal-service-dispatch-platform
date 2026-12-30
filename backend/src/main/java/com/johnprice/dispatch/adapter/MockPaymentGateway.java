package com.johnprice.dispatch.adapter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

/**
 * Offline payment simulator with the same contract as a real channel:
 * callbacks are HMAC-SHA256 signed with {@code app.payment.mock-secret},
 * so signature verification and idempotent callback handling are exercised
 * exactly as they will be with WeChat/Alipay. No real money moves.
 */
public class MockPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(MockPaymentGateway.class);

    private final String secret;

    public MockPaymentGateway(String secret) {
        this.secret = secret;
    }

    @Override
    public String channel() {
        return "MOCK";
    }

    @Override
    public Map<String, String> createPayment(String outTradeNo, BigDecimal amount, String subject) {
        log.info("[mock-pay] create outTradeNo={} amount={} subject={}", outTradeNo, amount, subject);
        return Map.of(
                "channel", channel(),
                "outTradeNo", outTradeNo,
                "amount", amount.toPlainString(),
                // Demo only: the client confirms via POST /api/payments/mock/{outTradeNo}/pay
                "payUrl", "/api/payments/mock/" + outTradeNo + "/pay");
    }

    /** Builds a correctly signed callback payload, as a real channel would send. */
    public Map<String, String> buildCallback(String outTradeNo, String channelTradeNo,
                                             BigDecimal amount, boolean success) {
        Map<String, String> params = new TreeMap<>();
        params.put("outTradeNo", outTradeNo);
        params.put("channelTradeNo", channelTradeNo);
        params.put("amount", amount.toPlainString());
        params.put("status", success ? "SUCCESS" : "FAILED");
        params.put("sign", sign(params));
        return params;
    }

    @Override
    public CallbackResult verifyCallback(Map<String, String> params) {
        String provided = params.get("sign");
        Map<String, String> unsigned = new TreeMap<>(params);
        unsigned.remove("sign");
        if (provided == null || !constantTimeEquals(sign(unsigned), provided)) {
            throw new IllegalArgumentException("invalid callback signature");
        }
        return new CallbackResult(
                params.get("outTradeNo"),
                params.get("channelTradeNo"),
                new BigDecimal(params.get("amount")),
                "SUCCESS".equals(params.get("status")));
    }

    @Override
    public String refund(String outTradeNo, String channelTradeNo, BigDecimal amount) {
        log.info("[mock-pay] refund outTradeNo={} channelTradeNo={} amount={}",
                outTradeNo, channelTradeNo, amount);
        return "MOCK-REFUND-" + outTradeNo;
    }

    private String sign(Map<String, String> params) {
        try {
            StringBuilder sb = new StringBuilder();
            new TreeMap<>(params).forEach((k, v) -> sb.append(k).append('=').append(v).append('&'));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("callback signing failed", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return java.security.MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
