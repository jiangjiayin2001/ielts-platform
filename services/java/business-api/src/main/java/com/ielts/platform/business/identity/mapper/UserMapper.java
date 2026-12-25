package com.ielts.platform.business.identity.mapper;

import com.ielts.platform.business.identity.domain.UserAccount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Native MyBatis mapper for the V10/V11 {@code users} + {@code user_profiles} tables.
 *
 * <p>SQL lives in {@code classpath:mappers/identity/UserMapper.xml}. Business rules (role checks,
 * status machines, idempotency) stay in the service layer; this interface only expresses row
 * reads and conditional writes. {@code updateStatus} is the ADR 0004 conditional UPDATE: the
 * expected status is part of the WHERE clause and the affected row count is returned.
 */
@Mapper
public interface UserMapper {

    UserAccount selectById(@Param("id") String id);

    UserAccount selectByEmail(@Param("email") String email);

    int insert(UserAccount account);

    int insertProfile(UserAccount account);

    int updateLastLoginAt(@Param("id") String id, @Param("lastLoginAt") Instant lastLoginAt);

    int updateStatus(
            @Param("id") String id,
            @Param("expectedStatus") String expectedStatus,
            @Param("targetStatus") String targetStatus,
            @Param("updatedAt") Instant updatedAt
    );

    int incrementFailedLogin(@Param("userId") UUID userId);

    int lockAccount(@Param("userId") UUID userId, @Param("lockedUntil") LocalDateTime lockedUntil);

    int unlockAccount(@Param("userId") UUID userId);

    int resetFailedLogin(@Param("userId") UUID userId);

    int updatePassword(
            @Param("userId") UUID userId,
            @Param("passwordHash") String hash,
            @Param("changedAt") LocalDateTime changedAt
    );
}
