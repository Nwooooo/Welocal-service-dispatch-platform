package com.johnprice.dispatch.adapter;

/** Geocoding / distance boundary; mock implementation for the demo. */
public interface MapGateway {

    /** Rough travel minutes between two region codes, used to sanity-check schedules. */
    int estimateTravelMinutes(String fromRegionCode, String toRegionCode);
}
