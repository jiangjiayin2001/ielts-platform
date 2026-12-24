package com.ielts.platform.business.admin.repository;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.domain.StudentQuery;
import com.ielts.platform.business.admin.domain.StudentSort;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC implementation against V10/V11 users + user_profiles + refresh_tokens.
 *
 * <p>Every value is bound through a {@link PreparedStatementSetter}; sort columns come from the
 * {@link StudentSort} whitelist enum. The list query, the COUNT(*) query and the CSV export all
 * share the single {@link #buildWhere(StudentQuery)} fragment so filters can never drift apart.
 */
@Repository
public class JdbcAdminStudentRepository implements AdminStudentRepository {

    private static final String ROLE_STUDENT = UserRole.STUDENT.name();

    private static final String FROM_JOIN = """
            FROM users u
            JOIN user_profiles p ON p.user_id = u.id
            """;

    private static final String SELECT_COLUMNS = """
            SELECT u.id, u.email, p.display_name, u.role, u.status, u.created_at,
                   u.last_login_at, p.`timezone`, p.locale
            """ + FROM_JOIN;

    private static final String SELECT_DETAIL = """
            SELECT u.id, u.email, p.display_name, u.role, u.status, u.created_at,
                   u.last_login_at, p.`timezone`, p.locale,
                   (SELECT COUNT(DISTINCT rt.family_id) FROM refresh_tokens rt
                     WHERE rt.user_id = u.id AND rt.revoked_at IS NULL AND rt.expires_at > ?) AS active_session_count
            """ + FROM_JOIN + "WHERE u.id = ? AND u.role = ?";

    private static final String COUNT_SQL = "SELECT COUNT(*) AS total " + FROM_JOIN;

    /**
     * Conditional status updates (T13 / D19): the stored status is part of the WHERE clause so
     * a concurrent change can never be overwritten. Both statements bind every value and use
     * the {@link UserRole#STUDENT} role constant instead of string concatenation.
     */
    private static final String UPDATE_STATUS_WHEN_EXPECTED =
            "UPDATE users SET status = ?, updated_at = ? WHERE id = ? AND role = ? AND status = ?";

    private static final String UPDATE_STATUS_WHEN_NOT_ALREADY =
            "UPDATE users SET status = ?, updated_at = ? WHERE id = ? AND role = ? AND status <> ?";

    private static final RowMapper<AdminStudentRecord> SUMMARY_MAPPER = (rs, rowNum) -> {
        Timestamp lastLogin = rs.getTimestamp("last_login_at");
        return new AdminStudentRecord(
                UUID.fromString(rs.getString("id")),
                rs.getString("email"),
                rs.getString("display_name"),
                StudentStatus.fromDatabase(rs.getString("status")),
                UserRole.valueOf(rs.getString("role")),
                rs.getString("timezone"),
                rs.getString("locale"),
                rs.getTimestamp("created_at").toInstant(),
                lastLogin == null ? null : lastLogin.toInstant(),
                0
        );
    };

    private static final RowMapper<AdminStudentRecord> DETAIL_MAPPER = (rs, rowNum) -> {
        Timestamp lastLogin = rs.getTimestamp("last_login_at");
        return new AdminStudentRecord(
                UUID.fromString(rs.getString("id")),
                rs.getString("email"),
                rs.getString("display_name"),
                StudentStatus.fromDatabase(rs.getString("status")),
                UserRole.valueOf(rs.getString("role")),
                rs.getString("timezone"),
                rs.getString("locale"),
                rs.getTimestamp("created_at").toInstant(),
                lastLogin == null ? null : lastLogin.toInstant(),
                rs.getInt("active_session_count")
        );
    };

    private final JdbcTemplate jdbcTemplate;

    public JdbcAdminStudentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<AdminStudentRecord> findStudents(StudentQuery query, StudentSort sort, int limit, long offset) {
        WhereClause where = buildWhere(query);
        String sql = SELECT_COLUMNS
                + where.sql()
                + " ORDER BY " + sort.column() + " " + sort.direction() + ", u.id ASC"
                + " LIMIT ? OFFSET ?";
        List<Object> args = new ArrayList<>(where.args());
        args.add(limit);
        args.add(offset);
        return jdbcTemplate.query(sql, bind(args), SUMMARY_MAPPER);
    }

    @Override
    public long countStudents(StudentQuery query) {
        WhereClause where = buildWhere(query);
        List<Long> totals = jdbcTemplate.query(COUNT_SQL + where.sql(), bind(where.args()),
                (rs, rowNum) -> rs.getLong("total"));
        return totals.isEmpty() ? 0L : totals.get(0);
    }

    @Override
    public Optional<AdminStudentRecord> findStudentById(UUID studentId, Instant now) {
        List<Object> args = List.of(Timestamp.from(now), studentId.toString(), ROLE_STUDENT);
        return jdbcTemplate.query(SELECT_DETAIL, bind(args), DETAIL_MAPPER).stream().findFirst();
    }

    @Override
    public int updateStatus(UUID studentId, StudentStatus status, StudentStatus expectedStatus, Instant now) {
        Timestamp updatedAt = Timestamp.from(now);
        if (expectedStatus != null) {
            List<Object> args = List.of(
                    status.toDatabase(),
                    updatedAt,
                    studentId.toString(),
                    ROLE_STUDENT,
                    expectedStatus.toDatabase()
            );
            return jdbcTemplate.update(UPDATE_STATUS_WHEN_EXPECTED, bind(args));
        }
        List<Object> args = List.of(
                status.toDatabase(),
                updatedAt,
                studentId.toString(),
                ROLE_STUDENT,
                status.toDatabase()
        );
        return jdbcTemplate.update(UPDATE_STATUS_WHEN_NOT_ALREADY, bind(args));
    }

    /**
     * Single source of truth for the admin filter: student role, optional status and optional
     * keyword on raw email / masked email / display name. Wildcards in the keyword are escaped
     * server-side by {@link LikePattern} and the SQL declares {@code ESCAPE '!'}.
     */
    private WhereClause buildWhere(StudentQuery query) {
        StringBuilder sql = new StringBuilder(" WHERE u.role = ?");
        List<Object> args = new ArrayList<>();
        args.add(ROLE_STUDENT);

        if (query.status() != null) {
            sql.append(" AND u.status = ?");
            args.add(query.status().toDatabase());
        }

        if (query.query() != null) {
            String pattern = LikePattern.containsPattern(query.query());
            sql.append(" AND (LOWER(u.email) LIKE LOWER(?) ESCAPE '!'")
                    .append(" OR LOWER(p.display_name) LIKE LOWER(?) ESCAPE '!'")
                    .append(" OR LOWER(CONCAT(LEFT(u.email, 1), '***@', SUBSTRING_INDEX(u.email, '@', -1)))")
                    .append(" LIKE LOWER(?) ESCAPE '!')");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        return new WhereClause(sql.toString(), List.copyOf(args));
    }

    private static PreparedStatementSetter bind(List<Object> args) {
        return ps -> {
            for (int index = 0; index < args.size(); index++) {
                ps.setObject(index + 1, args.get(index));
            }
        };
    }

    private record WhereClause(String sql, List<Object> args) {
    }
}
