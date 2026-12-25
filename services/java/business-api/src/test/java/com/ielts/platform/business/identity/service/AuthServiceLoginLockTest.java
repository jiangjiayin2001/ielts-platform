package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.config.AccountSecurityProperties;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.dto.AuthSession;
import com.ielts.platform.business.identity.dto.LoginRequest;
import com.ielts.platform.business.identity.repository.IdentityUserRepository;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T53a: consecutive-failure lockout and auto-unlock rules in {@link AuthService#login}. */
class AuthServiceLoginLockTest {

    private static final UUID USER_ID = UUID.fromString("7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final String EMAIL = "learner@example.com";
    private static final String RAW_PASSWORD = "WrongPass123!";
    private static final String STORED_HASH =
            "$2a$12$placeholderplaceholderplaceholderplaceholderplaceholderplaceholder";
    private static final String CLIENT_IP = "203.0.113.10";

    private final IdentityUserRepository userRepository = mock(IdentityUserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AccessTokenService accessTokenService = mock(AccessTokenService.class);
    private final AuthRateLimiter rateLimiter = mock(AuthRateLimiter.class);
    private final AuthAuditLogger auditLogger = mock(AuthAuditLogger.class);
    private final AccountSecurityProperties properties = new AccountSecurityProperties();

    private AuthService authService;

    @BeforeEach
    void setUp() {
        properties.setLockThreshold(5);
        properties.setLockDurationMinutes(15);
        when(rateLimiter.checkAndConsume(any(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(OptionalInt.empty());
        when(accessTokenService.issue(any(), any(), any())).thenReturn("access-token");
        when(accessTokenService.accessTtlSeconds()).thenReturn(900L);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                accessTokenService,
                rateLimiter,
                auditLogger,
                properties
        );
    }

    @Test
    void fifthWrongPasswordLocksTheAccountForFifteenMinutes() {
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(account(UserAccount.STATUS_ACTIVE, 4, null)));
        when(passwordEncoder.matches(RAW_PASSWORD, STORED_HASH)).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, RAW_PASSWORD), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(auth.code()).isEqualTo("INVALID_CREDENTIALS");
                });

        verify(userRepository).incrementFailedLogin(USER_ID);
        ArgumentCaptor<LocalDateTime> captor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(userRepository).lockAccount(eq(USER_ID), captor.capture());
        Instant lockedUntil = captor.getValue().toInstant(ZoneOffset.UTC);
        Instant expected = Instant.now().plus(Duration.ofMinutes(15));
        assertThat(lockedUntil).isBetween(expected.minusSeconds(10), expected.plusSeconds(10));
    }

    @Test
    void lockedAccountRejectsWith423WithoutCheckingPasswordOrIssuingTokens() {
        Instant lockedUntil = Instant.now().plus(Duration.ofMinutes(10));
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(account(UserAccount.STATUS_LOCKED, 5, lockedUntil)));

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, RAW_PASSWORD), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(auth.code()).isEqualTo("ACCOUNT_LOCKED");
                });

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(userRepository, never()).incrementFailedLogin(any());
        verify(refreshTokenRepository, never()).insert(any());
        verify(userRepository, never()).updateLastLogin(any(), any());
    }

    @Test
    void expiredLockIsAutoUnlockedBeforePasswordCheckAndLoginSucceeds() {
        Instant expiredLock = Instant.now().minus(Duration.ofMinutes(1));
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(account(UserAccount.STATUS_LOCKED, 5, expiredLock)));
        when(passwordEncoder.matches(RAW_PASSWORD, STORED_HASH)).thenReturn(true);

        AuthSession session = authService.login(new LoginRequest(EMAIL, RAW_PASSWORD), CLIENT_IP);

        assertThat(session).isNotNull();
        assertThat(session.accessToken()).isEqualTo("access-token");
        verify(userRepository).unlockAccount(USER_ID);
        verify(userRepository).updateLastLogin(eq(USER_ID), any(Instant.class));
        verify(userRepository, never()).incrementFailedLogin(any());
    }

    @Test
    void successfulLoginWithPreviousFailuresResetsTheFailureCounter() {
        when(userRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(account(UserAccount.STATUS_ACTIVE, 2, null)));
        when(passwordEncoder.matches(RAW_PASSWORD, STORED_HASH)).thenReturn(true);

        AuthSession session = authService.login(new LoginRequest(EMAIL, RAW_PASSWORD), CLIENT_IP);

        assertThat(session).isNotNull();
        verify(userRepository).resetFailedLogin(USER_ID);
        verify(userRepository, never()).incrementFailedLogin(any());
        verify(userRepository, never()).lockAccount(any(), any());
    }

    @Test
    void unknownEmailNeverWritesFailedLoginCounters() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());
        when(passwordEncoder.matches(eq(RAW_PASSWORD), any())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest(EMAIL, RAW_PASSWORD), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(auth.code()).isEqualTo("INVALID_CREDENTIALS");
                });

        verify(userRepository, never()).incrementFailedLogin(any());
        verify(userRepository, never()).lockAccount(any(), any());
        verify(userRepository, never()).updateLastLogin(any(), any());
    }

    private static UserAccount account(String status, int failedLoginCount, Instant lockedUntil) {
        return new UserAccount(
                USER_ID,
                EMAIL,
                STORED_HASH,
                UserRole.STUDENT,
                status,
                "Learner",
                "Asia/Shanghai",
                "zh-CN",
                Instant.parse("2026-12-24T00:00:00Z"),
                false,
                failedLoginCount,
                lockedUntil,
                null
        );
    }
}
