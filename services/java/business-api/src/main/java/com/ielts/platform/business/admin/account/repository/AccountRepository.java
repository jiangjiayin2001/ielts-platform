package com.ielts.platform.business.admin.account.repository;

import com.ielts.platform.business.admin.account.domain.AccountStatusCounts;
import com.ielts.platform.business.admin.account.domain.AdminAccountRecord;
import com.ielts.platform.business.admin.account.domain.NewAccount;
import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence boundary for administrator account management (T53b). Only STUDENT and ADMIN
 * accounts are visible here; OPS accounts are never returned by any account query.
 */
public interface AccountRepository {

    List<AdminAccountRecord> findAccounts(
            String role,
            List<String> statuses,
            String pattern,
            int limit,
            long offset
    );

    long countAccounts(String role, List<String> statuses, String pattern);

    /** Per-status buckets under the same role and keyword scope (ignores the status filter). */
    AccountStatusCounts countAccountsByStatus(String role, String pattern);

    Optional<AdminAccountRecord> findAccount(UUID userId);

    /**
     * Same row read as {@link #findAccount(UUID)} but with {@code SELECT ... FOR UPDATE}, used
     * by every write operation inside its transaction.
     */
    Optional<AdminAccountRecord> lockAccount(UUID userId);

    /** True when the id belongs to an OPS account (never returns any account field). */
    boolean existsOpsAccount(UUID userId);

    /**
     * Inserts users and user_profiles in one transaction.
     *
     * @throws org.springframework.dao.DuplicateKeyException when the unique email index conflicts
     */
    void insertAccount(NewAccount account);

    int updateStatus(UUID userId, String status, Instant updatedAt);

    int updateRole(UUID userId, UserRole role, Instant updatedAt);

    /** Writes the new hash with must_change_password = 1 and clears password_changed_at. */
    int resetPassword(UUID userId, String passwordHash, Instant updatedAt);

    /** Number of ACTIVE ADMIN accounts other than the excluded target. */
    long countActiveAdminsExcluding(UUID excludedUserId);
}
