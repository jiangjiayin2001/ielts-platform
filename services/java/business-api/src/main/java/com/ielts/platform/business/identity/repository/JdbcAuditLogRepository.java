package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.AuditEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcAuditLogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void record(AuditEntry entry) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (id, actor_user_id, actor_role, action, target_user_id, "
                        + "result, ip_address, trace_id, note, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entry.id().toString(),
                entry.actorUserId() == null ? null : entry.actorUserId().toString(),
                entry.actorRole(),
                entry.action(),
                entry.targetUserId() == null ? null : entry.targetUserId().toString(),
                entry.result(),
                entry.ipAddress(),
                entry.traceId(),
                entry.note(),
                Timestamp.from(entry.createdAt())
        );
    }
}
