package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.AuditEntry;

/** Persistence boundary for audit_logs (never stores credentials or tokens). */
public interface AuditLogRepository {

    void record(AuditEntry entry);
}
