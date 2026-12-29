package com.johnprice.dispatch.adapter;

/**
 * Third-party integration boundary. Production swaps in a real SMS provider
 * implementation; the demo ships a logging mock so the whole flow runs offline.
 */
public interface SmsGateway {

    void send(String phone, String templateCode, String content);
}
