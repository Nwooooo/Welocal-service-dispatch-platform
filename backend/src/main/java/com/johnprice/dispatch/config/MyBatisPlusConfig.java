package com.johnprice.dispatch.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import com.johnprice.dispatch.security.TenantContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.schema.Column;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Set;

/**
 * Tenant isolation is enforced at the SQL layer, not by hoping every service
 * method remembers a WHERE clause: the tenant interceptor appends
 * {@code tenant_id = <current tenant>} to every statement against tenant
 * tables. Platform admins (tenant 0) and unauthenticated bootstrap code
 * (seed data) run without the filter; service methods still check ownership
 * explicitly for single-row access.
 */
@Configuration
public class MyBatisPlusConfig {

    private static final Set<String> IGNORED_TABLES = Set.of("tenant");

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                Long tenantId = TenantContext.get();
                return new LongValue(tenantId == null ? TenantContext.PLATFORM_TENANT_ID : tenantId);
            }

            @Override
            public boolean ignoreInsert(java.util.List<Column> columns, String tenantIdColumn) {
                // Inserts always set tenant_id explicitly in the service layer
                // (seed data and platform operations create rows for other
                // tenants); the interceptor guards reads/updates/deletes.
                return true;
            }

            @Override
            public boolean ignoreTable(String tableName) {
                Long tenantId = TenantContext.get();
                if (tenantId == null || tenantId == TenantContext.PLATFORM_TENANT_ID) {
                    return true;
                }
                return IGNORED_TABLES.contains(tableName.toLowerCase());
            }
        }));
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        return interceptor;
    }
}
