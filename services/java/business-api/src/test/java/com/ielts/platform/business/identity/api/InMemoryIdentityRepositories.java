package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.RefreshTokenRecord;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.repository.IdentityUserRepository;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.dao.DuplicateKeyException;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test doubles that emulate the V10/V11 unique constraints, single-use refresh rotation and
 * last-login tracking without requiring a running MySQL instance.
 */
public final class InMemoryIdentityRepositories {

    private InMemoryIdentityRepositories() {
    }

    public static final class FakeIdentityUserRepository implements IdentityUserRepository {
        private final ConcurrentHashMap<String, UserAccount> byEmail = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, UserAccount> byId = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, Instant> lastLogins = new ConcurrentHashMap<>();

        @Override
        public Optional<UserAccount> findByEmail(String normalizedEmail) {
            return Optional.ofNullable(byEmail.get(normalizedEmail));
        }

        @Override
        public Optional<UserAccount> findById(UUID userId) {
            return Optional.ofNullable(byId.get(userId));
        }

        @Override
        public UserAccount insert(UserAccount account) {
            synchronized (byEmail) {
                if (byEmail.containsKey(account.email())) {
                    throw new DuplicateKeyException("Unique index uk_users_email");
                }
                byEmail.put(account.email(), account);
                byId.put(account.id(), account);
            }
            return account;
        }

        @Override
        public void updateLastLogin(UUID userId, Instant loggedInAt) {
            if (!byId.containsKey(userId)) {
                throw new IllegalStateException("Cannot update last login for an unknown user");
            }
            lastLogins.put(userId, loggedInAt);
        }

        public void updateRole(UUID userId, UserRole role) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                throw new IllegalArgumentException("User not found");
            }
            UserAccount updated = new UserAccount(
                    current.id(), current.email(), current.passwordHash(), role, current.status(),
                    current.displayName(), current.timezone(), current.locale(), current.createdAt(),
                    current.mustChangePassword(), current.failedLoginCount(), current.lockedUntil(),
                    current.passwordChangedAt());
            byId.put(userId, updated);
            byEmail.put(current.email(), updated);
        }

        @Override
        public int incrementFailedLogin(UUID userId) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                return 0;
            }
            replace(new UserAccount(
                    current.id(), current.email(), current.passwordHash(), current.role(),
                    current.status(), current.displayName(), current.timezone(), current.locale(),
                    current.createdAt(), current.mustChangePassword(),
                    current.failedLoginCount() + 1, current.lockedUntil(), current.passwordChangedAt()));
            return 1;
        }

        @Override
        public int lockAccount(UUID userId, LocalDateTime lockedUntil) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                return 0;
            }
            replace(new UserAccount(
                    current.id(), current.email(), current.passwordHash(), current.role(),
                    UserAccount.STATUS_LOCKED, current.displayName(), current.timezone(),
                    current.locale(), current.createdAt(), current.mustChangePassword(),
                    current.failedLoginCount(),
                    lockedUntil == null ? null : lockedUntil.toInstant(ZoneOffset.UTC),
                    current.passwordChangedAt()));
            return 1;
        }

        @Override
        public int unlockAccount(UUID userId) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                return 0;
            }
            replace(new UserAccount(
                    current.id(), current.email(), current.passwordHash(), current.role(),
                    UserAccount.STATUS_ACTIVE, current.displayName(), current.timezone(),
                    current.locale(), current.createdAt(), current.mustChangePassword(),
                    0, null, current.passwordChangedAt()));
            return 1;
        }

        @Override
        public int resetFailedLogin(UUID userId) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                return 0;
            }
            replace(new UserAccount(
                    current.id(), current.email(), current.passwordHash(), current.role(),
                    current.status(), current.displayName(), current.timezone(), current.locale(),
                    current.createdAt(), current.mustChangePassword(), 0,
                    current.lockedUntil(), current.passwordChangedAt()));
            return 1;
        }

        @Override
        public int updatePassword(UUID userId, String passwordHash, LocalDateTime changedAt) {
            UserAccount current = byId.get(userId);
            if (current == null) {
                return 0;
            }
            replace(new UserAccount(
                    current.id(), current.email(), passwordHash, current.role(),
                    current.status(), current.displayName(), current.timezone(), current.locale(),
                    current.createdAt(), false, current.failedLoginCount(), current.lockedUntil(),
                    changedAt == null ? null : changedAt.toInstant(ZoneOffset.UTC)));
            return 1;
        }

        private void replace(UserAccount updated) {
            byId.put(updated.id(), updated);
            byEmail.put(updated.email(), updated);
        }

        public UserAccount requireByEmail(String email) {
            UserAccount account = byEmail.get(email);
            if (account == null) {
                throw new AssertionError("Expected user not found: " + email);
            }
            return account;
        }

        /** Returns the last recorded login instant for the user, or {@code null} when never updated. */
        public Instant lastLoginAtOf(UUID userId) {
            return lastLogins.get(userId);
        }

        public void clear() {
            byEmail.clear();
            byId.clear();
            lastLogins.clear();
        }
    }

    public static final class FakeRefreshTokenRepository implements RefreshTokenRepository {
        private final ConcurrentHashMap<String, RefreshTokenRecord> byHash = new ConcurrentHashMap<>();
        private final List<UUID> revokeAllForUserCalls = new CopyOnWriteArrayList<>();

        @Override
        public RefreshTokenRecord insert(RefreshTokenRecord token) {
            if (byHash.putIfAbsent(token.tokenHash(), token) != null) {
                throw new DuplicateKeyException("Unique index uk_refresh_tokens_token_hash");
            }
            return token;
        }

        @Override
        public Optional<RefreshTokenRecord> findByTokenHash(String tokenHash) {
            return Optional.ofNullable(byHash.get(tokenHash));
        }

        @Override
        public int consume(UUID tokenId, String tokenHash, UUID replacementId, Instant now) {
            synchronized (byHash) {
                RefreshTokenRecord current = byHash.get(tokenHash);
                if (current == null || !current.id().equals(tokenId)
                        || current.revokedAt() != null || !current.expiresAt().isAfter(now)) {
                    return 0;
                }
                byHash.put(tokenHash, new RefreshTokenRecord(
                        current.id(), current.userId(), current.tokenHash(), current.familyId(),
                        current.expiresAt(), now, replacementId, current.createdAt()));
                return 1;
            }
        }

        @Override
        public int revokeFamily(UUID familyId, Instant now) {
            int revoked = 0;
            synchronized (byHash) {
                for (var entry : byHash.entrySet()) {
                    RefreshTokenRecord token = entry.getValue();
                    if (token.familyId().equals(familyId) && token.revokedAt() == null) {
                        entry.setValue(new RefreshTokenRecord(
                                token.id(), token.userId(), token.tokenHash(), token.familyId(),
                                token.expiresAt(), now, token.replacedBy(), token.createdAt()));
                        revoked++;
                    }
                }
            }
            return revoked;
        }

        @Override
        public int revokeAllForUser(UUID userId, Instant now) {
            revokeAllForUserCalls.add(userId);
            int revoked = 0;
            synchronized (byHash) {
                for (var entry : byHash.entrySet()) {
                    RefreshTokenRecord token = entry.getValue();
                    if (token.userId().equals(userId) && token.revokedAt() == null) {
                        entry.setValue(new RefreshTokenRecord(
                                token.id(), token.userId(), token.tokenHash(), token.familyId(),
                                token.expiresAt(), now, token.replacedBy(), token.createdAt()));
                        revoked++;
                    }
                }
            }
            return revoked;
        }

        public List<UUID> revokeAllForUserCalls() {
            return List.copyOf(revokeAllForUserCalls);
        }

        /** Number of refresh-token families of the user that still have a live (unrevoked) token. */
        public long liveFamilyCount(UUID userId) {
            return byHash.values().stream()
                    .filter(token -> token.userId().equals(userId) && token.revokedAt() == null)
                    .map(RefreshTokenRecord::familyId)
                    .distinct()
                    .count();
        }

        public void expireToken(String tokenHash, Instant newExpiresAt) {
            RefreshTokenRecord current = byHash.get(tokenHash);
            if (current == null) {
                throw new AssertionError("Refresh token not found");
            }
            byHash.put(tokenHash, new RefreshTokenRecord(
                    current.id(), current.userId(), current.tokenHash(), current.familyId(),
                    newExpiresAt, current.revokedAt(), current.replacedBy(), current.createdAt()));
        }

        public List<RefreshTokenRecord> byFamily(UUID familyId) {
            List<RefreshTokenRecord> result = new ArrayList<>();
            for (RefreshTokenRecord token : byHash.values()) {
                if (token.familyId().equals(familyId)) {
                    result.add(token);
                }
            }
            return result;
        }

        public void clear() {
            byHash.clear();
            revokeAllForUserCalls.clear();
        }
    }

    public static final class FakeAuditLogRepository implements AuditLogRepository {
        private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();

        @Override
        public void record(AuditEntry entry) {
            entries.add(entry);
        }

        public List<AuditEntry> entries() {
            return List.copyOf(entries);
        }

        public void clear() {
            entries.clear();
        }
    }
}
