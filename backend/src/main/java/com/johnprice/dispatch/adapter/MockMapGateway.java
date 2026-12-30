package com.johnprice.dispatch.adapter;

/** Selected by GatewayConfig when no real map provider is configured. */
public class MockMapGateway implements MapGateway {

    @Override
    public int estimateTravelMinutes(String fromRegionCode, String toRegionCode) {
        if (fromRegionCode == null || fromRegionCode.equals(toRegionCode)) {
            return 15;
        }
        return 45;
    }
}
