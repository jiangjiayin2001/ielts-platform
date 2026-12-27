package com.ielts.platform.business.admin.account.mapper;

import com.ielts.platform.business.admin.account.domain.AccountStatusCounts;
import com.ielts.platform.business.admin.account.domain.AdminAccountRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator account management (T53b).
 *
 * <p>SQL lives in {@code classpath:mappers/admin/account/AccountMapper.xml}. Every statement that
 * returns account data hard-codes {@code role IN ('STUDENT', 'ADMIN')} in the SQL itself, so an
 * OPS account can never be listed or selected through this mapper; only
 * {@link #countOpsAccountsById(String)} exists to distinguish an OPS target (403) from an
 * unknown id (404). Business branching (idempotent role change, last-admin protection, audit)
 * stays in the service layer.
 */
@Mapper
public interface AccountMapper {

    /** One page of STUDENT/ADMIN accounts matching the role, status and keyword filters. */
    List<AdminAccountRecord> selectAccounts(
            @Param("role") String role,
            @Param("statuses") List<String> statuses,
            @Param("pattern") String pattern,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    /** Total rows matching the exact same filters as {@link #selectAccounts}. */
    long countAccounts(
            @Param("role") String role,
            @Param("statuses") List<String> statuses,
            @Param("pattern") String pattern
    );

    /**
     * Status buckets under the same role and keyword scope (the status filter is deliberately
     * not applied so every bucket stays visible while a status filter is active).
     */
    AccountStatusCounts countAccountsByStatus(
            @Param("role") String role,
            @Param("pattern") String pattern
    );

    AdminAccountRecord selectAccountById(@Param("id") String id);

    /** Same hard-filtered row read as {@link #selectAccountById}, locked for the transaction. */
    AdminAccountRecord selectAccountByIdForUpdate(@Param("id") String id);

    /** Returns 1 when the id belongs to an OPS account, 0 otherwise; never returns account data. */
    long countOpsAccountsById(@Param("id") String id);

    int insertAccount(
            @Param("id") String id,
            @Param("email") String email,
            @Param("passwordHash") String passwordHash,
            @Param("role") String role,
            @Param("status") String status,
            @Param("mustChangePassword") boolean mustChangePassword,
            @Param("createdAt") Instant createdAt
    );

    int insertProfile(
            @Param("userId") String userId,
            @Param("displayName") String displayName,
            @Param("timezone") String timezone,
            @Param("locale") String locale,
            @Param("createdAt") Instant createdAt
    );

    int updateAccountStatus(
            @Param("userId") String userId,
            @Param("status") String status,
            @Param("updatedAt") Instant updatedAt
    );

    int updateAccountRole(
            @Param("userId") String userId,
            @Param("role") String role,
            @Param("updatedAt") Instant updatedAt
    );

    int updatePasswordHash(
            @Param("userId") String userId,
            @Param("passwordHash") String passwordHash,
            @Param("updatedAt") Instant updatedAt
    );

    /** Number of other ACTIVE ADMIN accounts (excludes the target being changed). */
    long countActiveAdminsExcluding(@Param("excludedId") String excludedId);
}
