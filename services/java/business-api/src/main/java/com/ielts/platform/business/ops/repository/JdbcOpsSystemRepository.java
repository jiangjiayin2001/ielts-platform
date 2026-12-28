package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsDomainCountsRow;
import com.ielts.platform.business.ops.domain.OpsStorageKindRow;
import com.ielts.platform.business.ops.domain.OpsTableSizeRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JDBC implementation of {@link OpsSystemRepository} (T98). Read-only aggregates over
 * {@code information_schema} and the business tables; no bound user input except the bounded
 * table limit, which is passed as a parameter.
 */
@Repository
public class JdbcOpsSystemRepository implements OpsSystemRepository {

    private static final String DATABASE_BYTES_SQL =
            "SELECT COALESCE(SUM(data_length + index_length), 0) FROM information_schema.tables "
                    + "WHERE table_schema = DATABASE()";
    private static final String TABLE_SIZES_SQL =
            "SELECT table_name, COALESCE(table_rows, 0), COALESCE(data_length, 0), "
                    + "COALESCE(index_length, 0) FROM information_schema.tables "
                    + "WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' "
                    + "ORDER BY (data_length + index_length) DESC, table_name ASC LIMIT ?";
    private static final String USER_ROLES_SQL =
            "SELECT role, COUNT(*) FROM users WHERE role IS NOT NULL GROUP BY role";
    private static final String DOMAIN_COUNTS_SQL =
            "SELECT (SELECT COUNT(*) FROM question_sets) AS question_sets, "
                    + "(SELECT COUNT(*) FROM questions) AS questions, "
                    + "(SELECT COUNT(*) FROM exam_papers) AS papers, "
                    + "(SELECT COUNT(*) FROM vocab_words) AS vocab_words, "
                    + "(SELECT COUNT(*) FROM assets) AS assets, "
                    + "(SELECT COUNT(*) FROM audit_logs) AS audit_logs, "
                    + "(SELECT COUNT(*) FROM ops_events) AS ops_events";
    private static final String STORAGE_BY_KIND_SQL =
            "SELECT kind, COUNT(*), COALESCE(SUM(size_bytes), 0) FROM assets GROUP BY kind ORDER BY kind";

    private final JdbcTemplate jdbcTemplate;

    public JdbcOpsSystemRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public String selectDatabaseVersion() {
        return jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
    }

    @Override
    public String selectSchemaVersion() {
        return jdbcTemplate.queryForObject(
                "SELECT version FROM flyway_schema_history WHERE success = 1 "
                        + "ORDER BY installed_rank DESC LIMIT 1",
                String.class);
    }

    @Override
    public long selectDatabaseBytes() {
        Long bytes = jdbcTemplate.queryForObject(DATABASE_BYTES_SQL, Long.class);
        return bytes == null ? 0L : bytes;
    }

    @Override
    public List<OpsTableSizeRow> selectTableSizes(int limit) {
        return jdbcTemplate.query(TABLE_SIZES_SQL, (rs, rowNum) -> new OpsTableSizeRow(
                rs.getString(1),
                rs.getLong(2),
                rs.getLong(3),
                rs.getLong(4)
        ), limit);
    }

    @Override
    public Map<String, Long> selectUserCountsByRole() {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbcTemplate.query(USER_ROLES_SQL, rs -> {
            counts.put(rs.getString(1), rs.getLong(2));
        });
        return counts;
    }

    @Override
    public OpsDomainCountsRow selectDomainCounts() {
        return jdbcTemplate.queryForObject(DOMAIN_COUNTS_SQL, (rs, rowNum) -> new OpsDomainCountsRow(
                rs.getLong("question_sets"),
                rs.getLong("questions"),
                rs.getLong("papers"),
                rs.getLong("vocab_words"),
                rs.getLong("assets"),
                rs.getLong("audit_logs"),
                rs.getLong("ops_events")
        ));
    }

    @Override
    public List<OpsStorageKindRow> selectStorageUsageByKind() {
        return jdbcTemplate.query(STORAGE_BY_KIND_SQL, (rs, rowNum) -> new OpsStorageKindRow(
                rs.getString(1),
                rs.getLong(2),
                rs.getLong(3)
        ));
    }
}
