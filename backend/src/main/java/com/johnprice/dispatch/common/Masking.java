package com.johnprice.dispatch.common;

/** Sensitive-data masking for logs. Never log full phone numbers, tokens or secrets. */
public final class Masking {

    private Masking() {
    }

    public static String phone(String phone) {
        if (phone == null || phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String secret(String value) {
        if (value == null || value.isEmpty()) {
            return "(empty)";
        }
        return value.length() <= 4 ? "****" : value.substring(0, 2) + "****";
    }
}
