package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.AuditLogQuery;
import com.ielts.platform.business.identity.domain.AuditLogRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * JDBC implementation of {@link AuditLogQueryRepository} (T98).
 *
 * <p>All user input is bound as a parameter; LIKE filters arrive already escaped with
 * {@code LikePattern} and use the shared {@code ESCAPE '!'} marker. The actor and target e-mail
 * addresses come from {@code LEFT JOIN users} so audit rows survive a deleted account. The list
 * is ordered newest first, ties broken by id, so paging stays stable when two rows share a
 * millisecond.
 */
@Repository
public class JdbcAuditLogQueryRepository implements AuditLogQueryRepository {

    private static final String SELECT_COLUMNS =
            "a.id, a.actor_user_id, actor.email AS actor_email, a.actor_role, a.action, "
                    + "a.target_user_id, target.email AS target_email, a.result, a.ip_address, "
                    + "a.trace_id, a.note, a.created_at";
    private static final String FROM_WITH_JOINS = " FROM audit_logs a"
            + " LEFT JOIN users actor ON actor.id = a.actor_user_id"
            + " LEFT JOIN users target ON target.id = a.target_user_id";
    private static final String FROM_PLAIN = " FROM audit_logs a";
    private static final String ORDER_AND_PAGE = " ORDER BY a.created_at DESC, a.id DESC LIMIT ? OFFSET ?";

    private static final RowMapper<AuditLogRow> ROW_MAPPER = (rs, rowNum) -> new AuditLogRow(
            rs.getString("id"),
            rs.getString("actor_user_id"),
            rs.getString("actor_email"),
            rs.getString("actor_role"),
            rs.getString("action"),
            rs.getString("target_user_id"),
            rs.getString("target_email"),
            rs.getString("result"),
            rs.getString("ip_address"),
            rs.getString("trace_id"),
            rs.getString("note"),
            rs.getTimestamp("created_at").toLocalDateTime()
    );

    private final JdbcTemplate jdbcTemplate;

    public JdbcAuditLogQueryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public long count(AuditLogQuery query) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT COUNT(*)" + FROM_PLAIN + whereClause(query, args);
        Long total = jdbcTemplate.queryForObject(sql, Long.class, args.toArray());
        return total == null ? 0L : total;
    }

    @Override
    public List<AuditLogRow> select(AuditLogQuery query) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT " + SELECT_COLUMNS + FROM_WITH_JOINS + whereClause(query, args) + ORDER_AND_PAGE;
        args.add(query.pageSize());
        args.add(query.offset());
        return jdbcTemplate.query(sql, ROW_MAPPER, args.toArray());
    }

    @Override
    public Optional<AuditLogRow> selectById(String auditId) {
        String sql = "SELECT " + SELECT_COLUMNS + FROM_WITH_JOINS + " WHERE a.id = ?";
        List<AuditLogRow> rows = jdbcTemplate.query(sql, ROW_MAPPER, auditId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public Map<String, Long> countByResult(AuditLogQuery query) {
        List<Object> args = new ArrayList<>();
        String sql = "SELECT a.result, COUNT(*)" + FROM_PLAIN + whereClause(query, args)
                + " GROUP BY a.result";
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            counts.put(rs.getString(1), rs.getLong(2));
        }, args.toArray());
        return counts;
    }

    private static String whereClause(AuditLogQuery query, List<Object> args) {
        StringBuilder sql = new StringBuilder(" WHERE 1 = 1");
        if (query.actorRole() != null) {
            sql.append(" AND a.actor_role = ?");
            args.add(query.actorRole());
        }
        if (query.actionPattern() != null) {
            sql.append(" AND a.action LIKE ? ESCAPE '!'");
            args.add(query.actionPattern());
        }
        if (query.result() != null) {
            sql.append(" AND a.result = ?");
            args.add(query.result());
        }
        if (query.keywordPattern() != null) {
            sql.append(" AND (a.action LIKE ? ESCAPE '!' OR a.note LIKE ? ESCAPE '!'"
                    + " OR a.ip_address LIKE ? ESCAPE '!' OR a.trace_id LIKE ? ESCAPE '!')");
            for (int i = 0; i < 4; i++) {
                args.add(query.keywordPattern());
            }
        }
        if (query.from() != null) {
            sql.append(" AND a.created_at >= ?");
            args.add(Timestamp.from(query.from()));
        }
        if (query.to() != null) {
            sql.append(" AND a.created_at <= ?");
            args.add(Timestamp.from(query.to()));
        }
        return sql.toString();
    }
}
