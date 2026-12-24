package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** JDBC implementation against V10 users + user_profiles; all SQL uses bound parameters. */
@Repository
public class JdbcIdentityUserRepository implements IdentityUserRepository {

    private static final String SELECT_COLUMNS = """
            SELECT u.id, u.email, u.password_hash, u.role, u.status, u.created_at,
                   p.display_name, p.timezone, p.locale
            FROM users u
            JOIN user_profiles p ON p.user_id = u.id
            """;

    private static final RowMapper<UserAccount> ROW_MAPPER = (rs, rowNum) -> new UserAccount(
            UUID.fromString(rs.getString("id")),
            rs.getString("email"),
            rs.getString("password_hash"),
            UserRole.valueOf(rs.getString("role")),
            rs.getString("status"),
            rs.getString("display_name"),
            rs.getString("timezone"),
            rs.getString("locale"),
            rs.getTimestamp("created_at").toInstant()
    );

    private final JdbcTemplate jdbcTemplate;

    public JdbcIdentityUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<UserAccount> findByEmail(String normalizedEmail) {
        return jdbcTemplate.query(SELECT_COLUMNS + " WHERE u.email = ?", ROW_MAPPER, normalizedEmail)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<UserAccount> findById(UUID userId) {
        return jdbcTemplate.query(SELECT_COLUMNS + " WHERE u.id = ?", ROW_MAPPER, userId.toString())
                .stream()
                .findFirst();
    }

    @Override
    @Transactional
    public UserAccount insert(UserAccount account) {
        Timestamp now = Timestamp.from(account.createdAt());
        jdbcTemplate.update(
                "INSERT INTO users (id, email, password_hash, role, status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                account.id().toString(),
                account.email(),
                account.passwordHash(),
                account.role().name(),
                account.status(),
                now,
                now
        );
        jdbcTemplate.update(
                "INSERT INTO user_profiles (user_id, display_name, `timezone`, locale, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                account.id().toString(),
                account.displayName(),
                account.timezone(),
                account.locale(),
                now,
                now
        );
        return account;
    }

    @Override
    public void updateLastLogin(UUID userId, Instant loggedInAt) {
        jdbcTemplate.update(
                "UPDATE users SET last_login_at = ? WHERE id = ?",
                Timestamp.from(loggedInAt),
                userId.toString()
        );
    }
}
