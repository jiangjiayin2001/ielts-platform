package com.ielts.platform.business.identity.repository;

import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.mapper.UserMapper;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit-level delegation contract of {@link MyBatisIdentityUserRepository} against a mocked
 * {@link UserMapper}: verifies the String UUID bridge, Optional wrapping and that
 * {@code insert} keeps its single {@code @Transactional} boundary covering both tables.
 */
class MyBatisIdentityUserRepositoryTest {

    private static final UUID USER_ID = UUID.fromString("7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final String USER_ID_TEXT = "7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d";
    private static final String EMAIL = "learner@example.com";
    private static final Instant CREATED_AT = Instant.parse("2026-12-24T08:00:00.123Z");
    private static final Instant LOGGED_IN_AT = Instant.parse("2026-12-24T09:30:00.456Z");

    private final UserMapper userMapper = mock(UserMapper.class);
    private final MyBatisIdentityUserRepository repository = new MyBatisIdentityUserRepository(userMapper);

    private static UserAccount account() {
        return new UserAccount(
                USER_ID,
                EMAIL,
                "$2a$12$placeholderplaceholderplaceholderplaceholderplaceholderplaceholder",
                UserRole.STUDENT,
                UserAccount.STATUS_ACTIVE,
                "Learner",
                "Asia/Shanghai",
                "zh-CN",
                CREATED_AT,
                false,
                0,
                null,
                null
        );
    }

    // --- insert ---

    @Test
    void insertWritesUsersRowThenProfileRowAndReturnsTheSameAccount() {
        UserAccount account = account();
        when(userMapper.insert(account)).thenReturn(1);
        when(userMapper.insertProfile(account)).thenReturn(1);

        UserAccount result = repository.insert(account);

        assertThat(result).isSameAs(account);
        InOrder order = inOrder(userMapper);
        order.verify(userMapper).insert(account);
        order.verify(userMapper).insertProfile(account);
        order.verifyNoMoreInteractions();
        verifyNoMoreInteractions(userMapper);
    }

    @Test
    void insertDeclaresSingleTransactionalBoundaryAndOtherMethodsDoNot() throws NoSuchMethodException {
        Method insert = MyBatisIdentityUserRepository.class.getMethod("insert", UserAccount.class);
        Transactional annotation = insert.getAnnotation(Transactional.class);
        assertThat(annotation).as("@Transactional on insert").isNotNull();
        assertThat(annotation.readOnly()).isFalse();
        assertThat(annotation.propagation()).isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRED);

        assertThat(MyBatisIdentityUserRepository.class
                .getMethod("findByEmail", String.class).getAnnotation(Transactional.class)).isNull();
        assertThat(MyBatisIdentityUserRepository.class
                .getMethod("findById", UUID.class).getAnnotation(Transactional.class)).isNull();
        assertThat(MyBatisIdentityUserRepository.class
                .getMethod("updateLastLogin", UUID.class, Instant.class).getAnnotation(Transactional.class)).isNull();
    }

    // --- findById ---

    @Test
    void findByIdPassesCanonicalUuidStringAndWrapsPresentRow() {
        UserAccount stored = account();
        when(userMapper.selectById(USER_ID_TEXT)).thenReturn(stored);

        Optional<UserAccount> result = repository.findById(USER_ID);

        assertThat(result).contains(stored);
        verify(userMapper).selectById(USER_ID_TEXT);
        verifyNoMoreInteractions(userMapper);
    }

    @Test
    void findByIdReturnsEmptyWhenMapperReturnsNull() {
        when(userMapper.selectById(USER_ID_TEXT)).thenReturn(null);

        Optional<UserAccount> result = repository.findById(USER_ID);

        assertThat(result).isEmpty();
        verify(userMapper).selectById(USER_ID_TEXT);
        verifyNoMoreInteractions(userMapper);
    }

    // --- findByEmail ---

    @Test
    void findByEmailPassesNormalizedEmailThroughAndWrapsResult() {
        UserAccount stored = account();
        when(userMapper.selectByEmail(EMAIL)).thenReturn(stored);

        Optional<UserAccount> result = repository.findByEmail(EMAIL);

        assertThat(result).contains(stored);
        verify(userMapper).selectByEmail(EMAIL);
        verifyNoMoreInteractions(userMapper);
    }

    @Test
    void findByEmailReturnsEmptyWhenMapperReturnsNull() {
        when(userMapper.selectByEmail(EMAIL)).thenReturn(null);

        Optional<UserAccount> result = repository.findByEmail(EMAIL);

        assertThat(result).isEmpty();
        verify(userMapper).selectByEmail(EMAIL);
        verifyNoMoreInteractions(userMapper);
    }

    // --- updateLastLogin ---

    @Test
    void updateLastLoginForwardsUuidStringAndTheSameInstantInstance() {
        repository.updateLastLogin(USER_ID, LOGGED_IN_AT);

        ArgumentCaptor<Instant> instantCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(userMapper).updateLastLoginAt(org.mockito.ArgumentMatchers.eq(USER_ID_TEXT), instantCaptor.capture());
        assertThat(instantCaptor.getValue()).isSameAs(LOGGED_IN_AT);
        assertThat(instantCaptor.getValue()).isEqualTo(LOGGED_IN_AT);
        verifyNoMoreInteractions(userMapper);
    }

    @Test
    void updateLastLoginNeverCallsOtherMapperMethods() {
        repository.updateLastLogin(USER_ID, LOGGED_IN_AT);

        verify(userMapper).updateLastLoginAt(anyString(), any(Instant.class));
        verifyNoMoreInteractions(userMapper);
    }
}
