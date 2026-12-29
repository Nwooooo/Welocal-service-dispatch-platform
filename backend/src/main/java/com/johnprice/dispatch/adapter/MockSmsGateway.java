package com.johnprice.dispatch.adapter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class MockSmsGateway implements SmsGateway {

    private static final Logger log = LoggerFactory.getLogger(MockSmsGateway.class);

    @Override
    public void send(String phone, String templateCode, String content) {
        log.info("[mock-sms] to={} template={} content={}", phone, templateCode, content);
    }
}
