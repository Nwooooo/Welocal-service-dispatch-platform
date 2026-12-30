package com.johnprice.dispatch.adapter;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Payment channel boundary. The demo ships a mock implementation; production
 * plugs in WeChat Pay / Alipay behind this interface without touching order
 * or settlement code. Channel credentials come from configuration only —
 * never hard-code merchant keys.
 */
public interface PaymentGateway {

    /** Channel code stored on the transaction: MOCK / WECHAT / ALIPAY. */
    String channel();

    /**
     * Creates a channel-side payment for an existing transaction.
     * Returns client invocation parameters (e.g. JSAPI / app pay params);
     * the mock returns a simulated pay URL instead.
     */
    Map<String, String> createPayment(String outTradeNo, BigDecimal amount, String subject);

    /**
     * Verifies a channel callback signature and extracts the fields we trust.
     * Throws IllegalArgumentException on a bad signature or malformed payload.
     */
    CallbackResult verifyCallback(Map<String, String> params);

    /** Requests a refund; returns the channel refund id. */
    String refund(String outTradeNo, String channelTradeNo, BigDecimal amount);

    record CallbackResult(String outTradeNo, String channelTradeNo,
                          BigDecimal amount, boolean success) {
    }
}
