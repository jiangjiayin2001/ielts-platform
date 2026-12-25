package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.mapper.UserMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * MyBatis implementation of {@link IdentityUserRepository} against V10/V11 users + user_profiles.
 *
 * <p>All SQL lives in {@code mappers/identity/UserMapper.xml}. {@link #insert(UserAccount)} keeps
 * its single {@code @Transactional} boundary covering both {@code users} and
 * {@code user_profiles}; the unique email conflict surfaces as Spring's
 * {@code DuplicateKeyException} through mybatis-spring's SQL error-code translation, matching
 * the previous JdbcTemplate behaviour that {@code AuthService} relies on.
 */
@Repository
public class MyBatisIdentityUserRepository implements IdentityUserRepository {

    private final UserMapper userMapper;

    public MyBatisIdentityUserRepository(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    @Override
    public Optional<UserAccount> findByEmail(String normalizedEmail) {
        return Optional.ofNullable(userMapper.selectByEmail(normalizedEmail));
    }

    @Override
    public Optional<UserAccount> findById(UUID userId) {
        return Optional.ofNullable(userMapper.selectById(userId.toString()));
    }

    @Override
    @Transactional
    public UserAccount insert(UserAccount account) {
        userMapper.insert(account);
        userMapper.insertProfile(account);
        return account;
    }

    @Override
    public void updateLastLogin(UUID userId, Instant loggedInAt) {
        userMapper.updateLastLoginAt(userId.toString(), loggedInAt);
    }

    @Override
    @Transactional
    public int incrementFailedLogin(UUID userId) {
        return userMapper.incrementFailedLogin(userId);
    }

    @Override
    @Transactional
    public int lockAccount(UUID userId, LocalDateTime lockedUntil) {
        return userMapper.lockAccount(userId, lockedUntil);
    }

    @Override
    @Transactional
    public int unlockAccount(UUID userId) {
        return userMapper.unlockAccount(userId);
    }

    @Override
    @Transactional
    public int resetFailedLogin(UUID userId) {
        return userMapper.resetFailedLogin(userId);
    }

    @Override
    @Transactional
    public int updatePassword(UUID userId, String passwordHash, LocalDateTime changedAt) {
        return userMapper.updatePassword(userId, passwordHash, changedAt);
    }
}
