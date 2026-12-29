package com.johnprice.dispatch.security;

/**
 * Holds the authenticated tenant for the current request.
 * Tenant 0 is the platform tenant: its admins see across tenants, so the
 * MyBatis-Plus tenant interceptor adds no filter for them.
 */
public final class TenantContext {

    public static final long PLATFORM_TENANT_ID = 0L;

    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long tenantId) {
        CURRENT.set(tenantId);
    }

    public static Long get() {
        return CURRENT.get();
    }

    public static long require() {
        Long tenantId = CURRENT.get();
        if (tenantId == null) {
            throw new IllegalStateException("tenant context is not set");
        }
        return tenantId;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
