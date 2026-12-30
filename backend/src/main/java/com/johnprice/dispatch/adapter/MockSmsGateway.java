package com.johnprice.dispatch.adapter;

import com.johnprice.dispatch.common.Masking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Selected by GatewayConfig when no real SMS provider is configured. */
public class MockSmsGateway implements SmsGateway {

    private static final Logger log = LoggerFactory.getLogger(MockSmsGateway.class);

    @Override
    public void send(String phone, String templateCode, String content) {
        log.info("[mock-sms] to={} template={} content={}", Masking.phone(phone), templateCode, content);
    }
}
