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

/**
 * Best-effort audit trail outside the caller's transaction; never logs secrets, tokens,
 * passwords or raw email addresses.
 */
@Component
public class AuthAuditLogger {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthAuditLogger.class);

    /** audit_logs.note is VARCHAR(255); reasons longer than this are truncated, never rejected. */
    private static final int MAX_NOTE_LENGTH = 255;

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
        write(action, actorUserId, actorRole, targetUserId, result, ipAddress);
    }

    /**
     * Variant used by admin management actions that must also store a non-secret operator
     * reason (D17: the suspension reason). The reason is persisted in
     * {@code audit_logs.note} (added by V11) and never contains request bodies, emails,
     * passwords or tokens.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void record(
            String action,
            UUID actorUserId,
            String actorRole,
            UUID targetUserId,
            String result,
            String ipAddress,
            String reason
    ) {
        String note = reason == null || reason.isBlank()
                ? null
                : reason.length() > MAX_NOTE_LENGTH ? reason.substring(0, MAX_NOTE_LENGTH) : reason;
        write(action, actorUserId, actorRole, targetUserId, result, ipAddress, note);
        if (note != null) {
            LOGGER.info("audit_reason action={} actorUserId={} actorRole={} targetUserId={} result={}",
                    action, actorUserId, actorRole, targetUserId, result);
        }
    }

    private void write(
            String action,
            UUID actorUserId,
            String actorRole,
            UUID targetUserId,
            String result,
            String ipAddress
    ) {
        write(action, actorUserId, actorRole, targetUserId, result, ipAddress, null);
    }

    private void write(
            String action,
            UUID actorUserId,
            String actorRole,
            UUID targetUserId,
            String result,
            String ipAddress,
            String note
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
                note,
                Instant.now()
        );
        try {
            repository.record(entry);
        } catch (DataAccessException ex) {
            LOGGER.warn("auth_audit_write_failed action={} result={}", action, result);
        }
    }
}
