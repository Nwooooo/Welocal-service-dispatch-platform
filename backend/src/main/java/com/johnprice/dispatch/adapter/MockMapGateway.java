package com.johnprice.dispatch.adapter;

import org.springframework.stereotype.Component;

@Component
public class MockMapGateway implements MapGateway {

    @Override
    public int estimateTravelMinutes(String fromRegionCode, String toRegionCode) {
        if (fromRegionCode == null || fromRegionCode.equals(toRegionCode)) {
            return 15;
        }
        return 45;
    }
}
