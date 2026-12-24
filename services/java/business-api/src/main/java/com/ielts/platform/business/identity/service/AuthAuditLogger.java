package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/** Best-effort audit trail outside the authentication transaction; never logs secrets. */
@Component
public class AuthAuditLogger {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthAuditLogger.class);

    private final AuditLogRepository repository;

    public AuthAuditLogger(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void record(
            String action,
            UUID actorUserId,
            String actorRole,
            UUID targetUserId,
            String result,
            String ipAddress
    ) {
        String traceId = MDC.get("trace_id");
        AuditEntry entry = new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                actorRole,
                action,
                targetUserId,
                result,
                ipAddress,
                traceId == null || traceId.length() > 32 ? null : traceId,
                Instant.now()
        );
        try {
            repository.record(entry);
        } catch (DataAccessException ex) {
            LOGGER.warn("auth_audit_write_failed action={} result={}", action, result);
        }
    }
}
