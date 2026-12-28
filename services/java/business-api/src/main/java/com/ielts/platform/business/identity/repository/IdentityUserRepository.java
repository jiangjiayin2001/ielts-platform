package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.UserAccount;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for users and user_profiles. */
public interface IdentityUserRepository {

    Optional<UserAccount> findByEmail(String normalizedEmail);

    Optional<UserAccount> findById(UUID userId);

    /**
     * Inserts users and user_profiles in one transaction.
     *
     * @throws org.springframework.dao.DuplicateKeyException when the unique email index conflicts
     */
    UserAccount insert(UserAccount account);

    /**
     * Records the last successful login as a single UPDATE on {@code users.last_login_at}
     * (V11). Failed logins must never call this method.
     */
    void updateLastLogin(UUID userId, Instant loggedInAt);

    /** Increments {@code users.failed_login_count} by one; only for an existing user. */
    int incrementFailedLogin(UUID userId);

    /** Marks the account LOCKED until the given UTC instant. */
    int lockAccount(UUID userId, LocalDateTime lockedUntil);

    /** Auto-unlock: status back to ACTIVE, failure counter 0 and locked_until cleared. */
    int unlockAccount(UUID userId);

    /** Clears the consecutive failure counter after a successful login. */
    int resetFailedLogin(UUID userId);

    /**
     * Writes the new password hash, sets {@code password_changed_at} to the given UTC instant
     * and clears {@code must_change_password} in the same UPDATE.
     */
    int updatePassword(UUID userId, String passwordHash, LocalDateTime changedAt);
}
