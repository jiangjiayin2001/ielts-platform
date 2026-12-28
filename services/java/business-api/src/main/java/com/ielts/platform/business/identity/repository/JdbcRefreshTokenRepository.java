package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.RefreshTokenRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** JDBC implementation against V10 refresh_tokens; all SQL uses bound parameters. */
@Repository
public class JdbcRefreshTokenRepository implements RefreshTokenRepository {

    private static final String SELECT_COLUMNS = """
            SELECT id, user_id, token_hash, family_id, expires_at, revoked_at, replaced_by, created_at
            FROM refresh_tokens
            """;

    private static final RowMapper<RefreshTokenRecord> ROW_MAPPER = (rs, rowNum) -> {
        Timestamp revokedAt = rs.getTimestamp("revoked_at");
        String replacedBy = rs.getString("replaced_by");
        return new RefreshTokenRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("user_id")),
                rs.getString("token_hash"),
                UUID.fromString(rs.getString("family_id")),
                rs.getTimestamp("expires_at").toInstant(),
                revokedAt == null ? null : revokedAt.toInstant(),
                replacedBy == null ? null : UUID.fromString(replacedBy),
                rs.getTimestamp("created_at").toInstant()
        );
    };

    private final JdbcTemplate jdbcTemplate;

    public JdbcRefreshTokenRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public RefreshTokenRecord insert(RefreshTokenRecord token) {
        jdbcTemplate.update(
                "INSERT INTO refresh_tokens (id, user_id, token_hash, family_id, expires_at, "
                        + "revoked_at, replaced_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                token.id().toString(),
                token.userId().toString(),
                token.tokenHash(),
                token.familyId().toString(),
                Timestamp.from(token.expiresAt()),
                token.revokedAt() == null ? null : Timestamp.from(token.revokedAt()),
                token.replacedBy() == null ? null : token.replacedBy().toString(),
                Timestamp.from(token.createdAt())
        );
        return token;
    }

    @Override
    public Optional<RefreshTokenRecord> findByTokenHash(String tokenHash) {
        return jdbcTemplate.query(SELECT_COLUMNS + " WHERE token_hash = ?", ROW_MAPPER, tokenHash)
                .stream()
                .findFirst();
    }

    @Override
    public int consume(UUID tokenId, String tokenHash, UUID replacementId, Instant now) {
        return jdbcTemplate.update(
                "UPDATE refresh_tokens SET revoked_at = ?, replaced_by = ? "
                        + "WHERE id = ? AND token_hash = ? AND revoked_at IS NULL AND expires_at > ?",
                Timestamp.from(now),
                replacementId.toString(),
                tokenId.toString(),
                tokenHash,
                Timestamp.from(now)
        );
    }

    @Override
    public int revokeFamily(UUID familyId, Instant now) {
        return jdbcTemplate.update(
                "UPDATE refresh_tokens SET revoked_at = ? WHERE family_id = ? AND revoked_at IS NULL",
                Timestamp.from(now),
                familyId.toString()
        );
    }

    @Override
    public int revokeAllForUser(UUID userId, Instant now) {
        return jdbcTemplate.update(
                "UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL",
                Timestamp.from(now),
                userId.toString()
        );
    }
}
