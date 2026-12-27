package com.ielts.platform.business.admin.account.repository;

import com.ielts.platform.business.admin.account.domain.AccountStatusCounts;
import com.ielts.platform.business.admin.account.domain.AdminAccountRecord;
import com.ielts.platform.business.admin.account.domain.NewAccount;
import com.ielts.platform.business.admin.account.mapper.AccountMapper;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * MyBatis implementation of {@link AccountRepository} (T53b). Thin by design: input is mapped
 * onto mapper parameters and rows back into domain records; all SQL lives in
 * {@code mappers/admin/account/AccountMapper.xml}.
 */
@Repository
public class MyBatisAccountRepository implements AccountRepository {

    /** Account provisioning defaults match the V10 column defaults / RegisterRequest defaults. */
    private static final String DEFAULT_TIMEZONE = "Asia/Shanghai";
    private static final String DEFAULT_LOCALE = "zh-CN";

    private final AccountMapper mapper;

    public MyBatisAccountRepository(AccountMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AdminAccountRecord> findAccounts(
            String role,
            List<String> statuses,
            String pattern,
            int limit,
            long offset
    ) {
        return mapper.selectAccounts(role, statuses, pattern, limit, offset);
    }

    @Override
    public long countAccounts(String role, List<String> statuses, String pattern) {
        return mapper.countAccounts(role, statuses, pattern);
    }

    @Override
    public AccountStatusCounts countAccountsByStatus(String role, String pattern) {
        AccountStatusCounts counts = mapper.countAccountsByStatus(role, pattern);
        return counts == null ? AccountStatusCounts.empty() : counts;
    }

    @Override
    public Optional<AdminAccountRecord> findAccount(UUID userId) {
        return Optional.ofNullable(mapper.selectAccountById(userId.toString()));
    }

    @Override
    public Optional<AdminAccountRecord> lockAccount(UUID userId) {
        return Optional.ofNullable(mapper.selectAccountByIdForUpdate(userId.toString()));
    }

    @Override
    public boolean existsOpsAccount(UUID userId) {
        return mapper.countOpsAccountsById(userId.toString()) > 0;
    }

    @Override
    @Transactional
    public void insertAccount(NewAccount account) {
        String userId = account.userId().toString();
        mapper.insertAccount(
                userId,
                account.email(),
                account.passwordHash(),
                account.role().name(),
                account.status(),
                account.mustChangePassword(),
                account.createdAt()
        );
        mapper.insertProfile(
                userId,
                account.displayName(),
                DEFAULT_TIMEZONE,
                DEFAULT_LOCALE,
                account.createdAt()
        );
    }

    @Override
    public int updateStatus(UUID userId, String status, Instant updatedAt) {
        return mapper.updateAccountStatus(userId.toString(), status, updatedAt);
    }

    @Override
    public int updateRole(UUID userId, UserRole role, Instant updatedAt) {
        return mapper.updateAccountRole(userId.toString(), role.name(), updatedAt);
    }

    @Override
    public int resetPassword(UUID userId, String passwordHash, Instant updatedAt) {
        return mapper.updatePasswordHash(userId.toString(), passwordHash, updatedAt);
    }

    @Override
    public long countActiveAdminsExcluding(UUID excludedUserId) {
        return mapper.countActiveAdminsExcluding(excludedUserId.toString());
    }
}
