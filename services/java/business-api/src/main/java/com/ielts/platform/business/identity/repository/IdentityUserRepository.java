package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.UserAccount;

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
}
