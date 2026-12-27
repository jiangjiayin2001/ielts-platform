package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.config.AccountSecurityProperties;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.dto.ChangePasswordRequest;
import com.ielts.platform.business.identity.dto.PasswordChangedDto;
import com.ielts.platform.business.identity.repository.IdentityUserRepository;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** T53a: POST /api/v1/me/password business rules in {@link AuthService#changePassword}. */
class AuthServiceChangePasswordTest {

    private static final UUID USER_ID = UUID.fromString("7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d");
    private static final String EMAIL = "learner@example.com";
    private static final String CURRENT_PASSWORD = "Ielts2026!";
    private static final String NEW_PASSWORD = "Ielts2027#New";
    private static final String STORED_HASH =
            "$2a$12$placeholderplaceholderplaceholderplaceholderplaceholderplaceholder";
    private static final String NEW_HASH =
            "$2a$12$newnewnewnewnewnewnewnewnewnewnewnewnewnewnewnewnewnewnewne";
    private static final String CLIENT_IP = "203.0.113.10";

    private final IdentityUserRepository userRepository = mock(IdentityUserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AccessTokenService accessTokenService = mock(AccessTokenService.class);
    private final AuthRateLimiter rateLimiter = mock(AuthRateLimiter.class);
    private final AuthAuditLogger auditLogger = mock(AuthAuditLogger.class);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(rateLimiter.checkAndConsume(any(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(OptionalInt.empty());
        when(accessTokenService.accessTtlSeconds()).thenReturn(900L);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                accessTokenService,
                rateLimiter,
                auditLogger,
                new AccountSecurityProperties()
        );
    }

    @Test
    void wrongCurrentPasswordReturns401AndWritesNothing() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(CURRENT_PASSWORD, STORED_HASH)).thenReturn(false);

        assertThatThrownBy(() -> authService.changePassword(
                USER_ID, new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(auth.code()).isEqualTo("INVALID_CREDENTIALS");
                });

        verify(userRepository, never()).incrementFailedLogin(any());
        verify(userRepository, never()).updatePassword(any(), anyString(), any());
        verify(refreshTokenRepository, never()).revokeAllForUser(any(), any());
        verifyNoInteractions(auditLogger);
    }

    @Test
    void sameNewPasswordReturns400PasswordUnchanged() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(CURRENT_PASSWORD, STORED_HASH)).thenReturn(true);

        assertThatThrownBy(() -> authService.changePassword(
                USER_ID, new ChangePasswordRequest(CURRENT_PASSWORD, CURRENT_PASSWORD), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("PASSWORD_UNCHANGED");
                    assertThat(auth.getMessage()).isEqualTo("新密码不能和当前密码相同");
                });

        verify(userRepository, never()).updatePassword(any(), anyString(), any());
        verify(refreshTokenRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void weakNewPasswordReturns400WeakPassword() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(CURRENT_PASSWORD, STORED_HASH)).thenReturn(true);

        assertThatThrownBy(() -> authService.changePassword(
                USER_ID, new ChangePasswordRequest(CURRENT_PASSWORD, "abcdefgh"), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                });

        verify(userRepository, never()).updatePassword(any(), anyString(), any());
        verify(refreshTokenRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void successfulChangeUpdatesPasswordRevokesAllSessionsAndAuditsOnce() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(account()));
        when(passwordEncoder.matches(CURRENT_PASSWORD, STORED_HASH)).thenReturn(true);
        when(passwordEncoder.encode(NEW_PASSWORD)).thenReturn(NEW_HASH);

        PasswordChangedDto result = authService.changePassword(
                USER_ID, new ChangePasswordRequest(CURRENT_PASSWORD, NEW_PASSWORD), CLIENT_IP);

        assertThat(result.changed()).isTrue();
        ArgumentCaptor<LocalDateTime> changedAtCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(userRepository).updatePassword(eq(USER_ID), eq(NEW_HASH), changedAtCaptor.capture());
        Instant changedAt = changedAtCaptor.getValue().toInstant(ZoneOffset.UTC);
        assertThat(changedAt).isBetween(Instant.now().minusSeconds(10), Instant.now().plusSeconds(10));
        verify(refreshTokenRepository).revokeAllForUser(eq(USER_ID), any(Instant.class));
        verify(auditLogger).record(
                eq("PASSWORD_CHANGED"), eq(USER_ID), eq("STUDENT"), isNull(), eq("SUCCESS"), eq(CLIENT_IP));
        verify(userRepository, never()).incrementFailedLogin(any());
    }

    private static UserAccount account() {
        return new UserAccount(
                USER_ID,
                EMAIL,
                STORED_HASH,
                UserRole.STUDENT,
                UserAccount.STATUS_ACTIVE,
                "Learner",
                "Asia/Shanghai",
                "zh-CN",
                Instant.parse("2026-12-24T00:00:00Z"),
                true,
                0,
                null,
                null
        );
    }
}
