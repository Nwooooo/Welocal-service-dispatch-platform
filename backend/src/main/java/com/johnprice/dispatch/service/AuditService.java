package com.johnprice.dispatch.service;

import com.johnprice.dispatch.domain.AuditLog;
import com.johnprice.dispatch.mapper.AuditLogMapper;
import com.johnprice.dispatch.security.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Writes audit rows best-effort: an audit failure must never break the
 * business operation, but it is logged loudly.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogMapper auditLogMapper;

    public AuditService(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    public void record(Long tenantId, Long operatorId, String operatorRole, String action,
                       String targetType, String targetId, String detail, String clientIp) {
        try {
            Long previous = TenantContext.get();
            try {
                // Audit rows are written unscoped; tenant_id is stored explicitly.
                TenantContext.set(TenantContext.PLATFORM_TENANT_ID);
                AuditLog row = new AuditLog();
                row.setTenantId(tenantId == null ? TenantContext.PLATFORM_TENANT_ID : tenantId);
                row.setOperatorId(operatorId);
                row.setOperatorRole(operatorRole);
                row.setAction(action);
                row.setTargetType(targetType);
                row.setTargetId(targetId);
                row.setDetail(detail);
                row.setClientIp(clientIp);
                auditLogMapper.insert(row);
            } finally {
                TenantContext.set(previous);
            }
        } catch (RuntimeException e) {
            log.error("audit write failed action={} target={}:{}", action, targetType, targetId, e);
        }
    }
}
