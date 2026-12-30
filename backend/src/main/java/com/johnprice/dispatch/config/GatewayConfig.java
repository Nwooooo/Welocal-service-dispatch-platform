package com.johnprice.dispatch.config;

import com.johnprice.dispatch.adapter.MapGateway;
import com.johnprice.dispatch.adapter.MockMapGateway;
import com.johnprice.dispatch.adapter.MockPaymentGateway;
import com.johnprice.dispatch.adapter.MockSmsGateway;
import com.johnprice.dispatch.adapter.PaymentGateway;
import com.johnprice.dispatch.adapter.SmsGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Third-party gateway selection, driven entirely by configuration:
 *
 * <ul>
 *   <li>Unconfigured (default): mock implementations, loudly logged at
 *       startup so a production deploy can never silently run on mocks.</li>
 *   <li>Configured provider without an implementation yet: fail fast at
 *       startup instead of silently dropping SMS / payments.</li>
 * </ul>
 *
 * Real provider credentials are supplied via environment variables
 * (see docs/deployment.md); they are never committed.
 */
@Configuration
public class GatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);

    @Bean
    public SmsGateway smsGateway(
            @Value("${app.sms.provider:mock}") String provider,
            @Value("${app.sms.access-key:}") String accessKey) {
        if ("mock".equalsIgnoreCase(provider) || accessKey.isBlank()) {
            log.warn("SMS gateway: MOCK mode (provider={}, key configured={}). "
                    + "No real SMS will be sent.", provider, !accessKey.isBlank());
            return new MockSmsGateway();
        }
        throw new IllegalStateException(
                "app.sms.provider=" + provider + " is configured but no real SMS implementation "
                        + "is bundled yet; implement SmsGateway for the provider or unset the key");
    }

    @Bean
    public MapGateway mapGateway(
            @Value("${app.map.provider:mock}") String provider,
            @Value("${app.map.api-key:}") String apiKey) {
        if ("mock".equalsIgnoreCase(provider) || apiKey.isBlank()) {
            log.warn("Map gateway: MOCK mode (provider={}, key configured={}). "
                    + "Travel estimates are rough constants.", provider, !apiKey.isBlank());
            return new MockMapGateway();
        }
        throw new IllegalStateException(
                "app.map.provider=" + provider + " is configured but no real map implementation "
                        + "is bundled yet; implement MapGateway for the provider or unset the key");
    }

    @Bean
    public PaymentGateway paymentGateway(
            @Value("${app.payment.channel:mock}") String channel,
            @Value("${app.payment.mock-secret:demo-mock-pay-secret}") String mockSecret,
            @Value("${app.payment.wechat.mch-id:}") String wechatMchId,
            @Value("${app.payment.alipay.app-id:}") String alipayAppId) {
        switch (channel.toLowerCase()) {
            case "mock" -> {
                log.warn("Payment gateway: MOCK channel. No real money moves; "
                        + "set app.payment.channel=wechat|alipay with merchant credentials for production.");
                return new MockPaymentGateway(mockSecret);
            }
            case "wechat" -> throw new IllegalStateException(
                    "WeChat Pay channel selected (mch-id configured=" + !wechatMchId.isBlank()
                            + ") but the real implementation is not bundled yet; "
                            + "implement PaymentGateway against the WeChat Pay API v3");
            case "alipay" -> throw new IllegalStateException(
                    "Alipay channel selected (app-id configured=" + !alipayAppId.isBlank()
                            + ") but the real implementation is not bundled yet; "
                            + "implement PaymentGateway against the Alipay open API");
            default -> throw new IllegalStateException("unknown app.payment.channel: " + channel);
        }
    }
}
