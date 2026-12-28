package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.AuditLogQuery;
import com.ielts.platform.business.identity.domain.AuditLogRow;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Read-only persistence boundary over {@code audit_logs} for the operations audit trail (T98).
 * Writes stay with {@link AuditLogRepository}; this boundary never inserts or updates.
 */
public interface AuditLogQueryRepository {

    long count(AuditLogQuery query);

    List<AuditLogRow> select(AuditLogQuery query);

    Optional<AuditLogRow> selectById(String auditId);

    /** Success/failure counts of the same filter, keyed by the {@code result} column. */
    Map<String, Long> countByResult(AuditLogQuery query);
}
