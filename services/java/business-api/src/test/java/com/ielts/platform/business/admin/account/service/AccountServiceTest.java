package com.ielts.platform.business.admin.account.service;

import com.ielts.platform.business.admin.account.domain.AccountErrorCodes;
import com.ielts.platform.business.admin.account.domain.AdminAccountRecord;
import com.ielts.platform.business.admin.account.domain.NewAccount;
import com.ielts.platform.business.admin.account.dto.AccountSessionsRevokedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountCreatedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountResetDataDto;
import com.ielts.platform.business.admin.account.dto.CreateAccountRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountRoleRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountStatusRequest;
import com.ielts.platform.business.admin.account.repository.AccountRepository;
import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.identity.service.PasswordPolicy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T53b account-management service rules. Repository, refresh-token store, password encoder and
 * audit logger are mocked so assertions describe the service contract (one-time password
 * policy, OPS/self/last-admin protections, session revocation and audit actions) while SQL
 * lives in {@code mappers/admin/account/AccountMapper.xml}.
 */
class AccountServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID TARGET_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final String CLIENT_IP = "203.0.113.50";
    private static final String ENCODED_HASH = "$2a$12$encoded-hash-placeholder-placeholder-placeholder-placeholder";

    private AccountRepository accountRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private PasswordEncoder passwordEncoder;
    private AuthAuditLogger auditLogger;
    private AccountService service;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        auditLogger = mock(AuthAuditLogger.class);
        service = new AccountService(
                accountRepository, refreshTokenRepository, passwordEncoder, auditLogger);
        authenticateAdmin();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("创建账号：初始密码满足 PasswordPolicy，响应含明文且 mustChangePassword=true，encode 只调用一次")
    void createAccountGeneratesPolicyCompliantOneTimePassword() {
        when(passwordEncoder.encode(anyString())).thenReturn(ENCODED_HASH);
        CreateAccountRequest request = new CreateAccountRequest(
                "  Teacher01@Example.com  ", "王老师", "ADMIN");

        AdminAccountCreatedDataDto result = service.createAccount(request, CLIENT_IP);

        String initialPassword = result.initialPassword();
        assertThat(initialPassword).hasSize(16);
        assertThat(initialPassword).containsPattern("[A-Z]")
                .containsPattern("[a-z]")
                .containsPattern("[0-9]")
                .containsPattern("[!@#$%^&*]");
        // Real policy check: the generated password passes the shared PasswordPolicy unchanged.
        assertThatCode(() -> PasswordPolicy.validate(initialPassword)).doesNotThrowAnyException();

        assertThat(result.account().mustChangePassword()).isTrue();
        assertThat(result.account().role()).isEqualTo("ADMIN");
        assertThat(result.account().status()).isEqualTo("ACTIVE");
        assertThat(result.account().email()).isEqualTo("teacher01@example.com");
        assertThat(result.account().failedLoginCount()).isZero();
        assertThat(result.account().lockedUntil()).isNull();
        assertThat(result.account().lastActiveAt()).isNull();

        verify(passwordEncoder, times(1)).encode(initialPassword);

        ArgumentCaptor<NewAccount> newAccountCaptor = ArgumentCaptor.forClass(NewAccount.class);
        verify(accountRepository).insertAccount(newAccountCaptor.capture());
        NewAccount saved = newAccountCaptor.getValue();
        assertThat(saved.passwordHash()).isEqualTo(ENCODED_HASH);
        assertThat(saved.passwordHash()).isNotEqualTo(initialPassword);
        assertThat(saved.email()).isEqualTo("teacher01@example.com");
        assertThat(saved.role()).isEqualTo(UserRole.ADMIN);
        assertThat(saved.status()).isEqualTo("ACTIVE");
        assertThat(saved.mustChangePassword()).isTrue();
    }

    @Test
    @DisplayName("创建账号：role = OPS 返回 400 ACCOUNT_ROLE_NOT_ALLOWED，且不生成密码也不落库")
    void createAccountRejectsOpsRole() {
        CreateAccountRequest request = new CreateAccountRequest(
                "ops01@example.com", "运维一号", "OPS");

        assertThatThrownBy(() -> service.createAccount(request, CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(adminEx.code()).isEqualTo(AccountErrorCodes.ACCOUNT_ROLE_NOT_ALLOWED);
                });

        verifyNoInteractions(passwordEncoder);
        verifyNoInteractions(accountRepository);
    }

    @Test
    @DisplayName("改状态：目标是自己返回 403 ACCOUNT_SELF_OPERATION，不做任何写入")
    void updateStatusRejectsSelfTarget() {
        when(accountRepository.lockAccount(ADMIN_ID))
                .thenReturn(Optional.of(account(ADMIN_ID, UserRole.ADMIN, "ACTIVE")));

        assertThatThrownBy(() -> service.updateStatus(
                ADMIN_ID.toString(), new UpdateAccountStatusRequest("DISABLED"), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(adminEx.code()).isEqualTo(AccountErrorCodes.ACCOUNT_SELF_OPERATION);
                });

        verify(accountRepository, never()).updateStatus(any(), any(), any());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    @DisplayName("改状态：目标是 OPS 返回 403 ACCOUNT_NOT_MANAGEABLE")
    void updateStatusRejectsOpsTarget() {
        when(accountRepository.lockAccount(TARGET_ID)).thenReturn(Optional.empty());
        when(accountRepository.existsOpsAccount(TARGET_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.updateStatus(
                TARGET_ID.toString(), new UpdateAccountStatusRequest("DISABLED"), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(adminEx.code()).isEqualTo(AccountErrorCodes.ACCOUNT_NOT_MANAGEABLE);
                });

        verify(accountRepository, never()).updateStatus(any(), any(), any());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    @DisplayName("改状态：停用最后一个 ACTIVE ADMIN 返回 409 LAST_ADMIN_PROTECTED")
    void updateStatusProtectsLastActiveAdmin() {
        when(accountRepository.lockAccount(TARGET_ID))
                .thenReturn(Optional.of(account(TARGET_ID, UserRole.ADMIN, "ACTIVE")));
        when(accountRepository.countActiveAdminsExcluding(TARGET_ID)).thenReturn(0L);

        assertThatThrownBy(() -> service.updateStatus(
                TARGET_ID.toString(), new UpdateAccountStatusRequest("DISABLED"), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AccountErrorCodes.LAST_ADMIN_PROTECTED);
                });

        verify(accountRepository, never()).updateStatus(any(), any(), any());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    @DisplayName("改角色：降级最后一个 ACTIVE ADMIN 返回 409 LAST_ADMIN_PROTECTED")
    void updateRoleProtectsLastActiveAdmin() {
        when(accountRepository.lockAccount(TARGET_ID))
                .thenReturn(Optional.of(account(TARGET_ID, UserRole.ADMIN, "ACTIVE")));
        when(accountRepository.countActiveAdminsExcluding(TARGET_ID)).thenReturn(0L);

        assertThatThrownBy(() -> service.updateRole(
                TARGET_ID.toString(), new UpdateAccountRoleRequest("STUDENT"), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AccountErrorCodes.LAST_ADMIN_PROTECTED);
                });

        verify(accountRepository, never()).updateRole(any(), any(), any());
        verifyNoInteractions(refreshTokenRepository);
    }

    @Test
    @DisplayName("重置密码：撤销全部 refresh token 并把 mustChangePassword 置 1")
    void resetPasswordRevokesSessionsAndMarksMustChange() {
        when(passwordEncoder.encode(anyString())).thenReturn(ENCODED_HASH);
        when(accountRepository.lockAccount(TARGET_ID))
                .thenReturn(Optional.of(account(TARGET_ID, UserRole.STUDENT, "ACTIVE")));
        when(accountRepository.resetPassword(eq(TARGET_ID), anyString(), any(Instant.class)))
                .thenReturn(1);

        AdminAccountResetDataDto result = service.resetPassword(TARGET_ID.toString(), CLIENT_IP);

        assertThatCode(() -> PasswordPolicy.validate(result.initialPassword()))
                .doesNotThrowAnyException();
        assertThat(result.account().mustChangePassword()).isTrue();
        verify(passwordEncoder).encode(result.initialPassword());
        verify(accountRepository).resetPassword(
                eq(TARGET_ID), eq(ENCODED_HASH), any(Instant.class));
        verify(refreshTokenRepository).revokeAllForUser(eq(TARGET_ID), any(Instant.class));
    }

    @Test
    @DisplayName("强制下线：revoked 条数为 0 也返回成功")
    void revokeSessionsSucceedsEvenWithZeroLiveTokens() {
        when(accountRepository.lockAccount(TARGET_ID))
                .thenReturn(Optional.of(account(TARGET_ID, UserRole.STUDENT, "ACTIVE")));
        when(refreshTokenRepository.revokeAllForUser(eq(TARGET_ID), any(Instant.class)))
                .thenReturn(0);

        AccountSessionsRevokedDataDto result = service.revokeSessions(
                TARGET_ID.toString(), CLIENT_IP);

        assertThat(result.revoked()).isTrue();
        verify(refreshTokenRepository).revokeAllForUser(eq(TARGET_ID), any(Instant.class));
    }

    @Test
    @DisplayName("五个写操作都写审计，action 字符串正确且审计理由不含初始密码")
    void allFiveWriteActionsRecordExactAuditActions() {
        when(passwordEncoder.encode(anyString())).thenReturn(ENCODED_HASH);
        when(accountRepository.lockAccount(TARGET_ID))
                .thenReturn(Optional.of(account(TARGET_ID, UserRole.STUDENT, "ACTIVE")));
        when(accountRepository.updateStatus(eq(TARGET_ID), eq("DISABLED"), any(Instant.class)))
                .thenReturn(1);
        when(accountRepository.updateRole(eq(TARGET_ID), eq(UserRole.ADMIN), any(Instant.class)))
                .thenReturn(1);
        when(accountRepository.resetPassword(eq(TARGET_ID), anyString(), any(Instant.class)))
                .thenReturn(1);

        AdminAccountCreatedDataDto created = service.createAccount(
                new CreateAccountRequest("teacher02@example.com", "李老师", "ADMIN"), CLIENT_IP);
        service.updateStatus(
                TARGET_ID.toString(), new UpdateAccountStatusRequest("DISABLED"), CLIENT_IP);
        service.updateRole(
                TARGET_ID.toString(), new UpdateAccountRoleRequest("ADMIN"), CLIENT_IP);
        AdminAccountResetDataDto reset = service.resetPassword(TARGET_ID.toString(), CLIENT_IP);
        service.revokeSessions(TARGET_ID.toString(), CLIENT_IP);

        ArgumentCaptor<String> reasonCaptor = ArgumentCaptor.forClass(String.class);
        verify(auditLogger).record(
                eq("ACCOUNT_CREATED"), eq(ADMIN_ID), eq("ADMIN"), any(UUID.class),
                eq("SUCCESS"), eq(CLIENT_IP), reasonCaptor.capture());
        verify(auditLogger).record(
                eq("ACCOUNT_STATUS_CHANGED"), eq(ADMIN_ID), eq("ADMIN"), eq(TARGET_ID),
                eq("SUCCESS"), eq(CLIENT_IP), reasonCaptor.capture());
        verify(auditLogger).record(
                eq("ACCOUNT_ROLE_CHANGED"), eq(ADMIN_ID), eq("ADMIN"), eq(TARGET_ID),
                eq("SUCCESS"), eq(CLIENT_IP), reasonCaptor.capture());
        verify(auditLogger).record(
                eq("ACCOUNT_PASSWORD_RESET"), eq(ADMIN_ID), eq("ADMIN"), eq(TARGET_ID),
                eq("SUCCESS"), eq(CLIENT_IP), reasonCaptor.capture());
        verify(auditLogger).record(
                eq("ACCOUNT_SESSIONS_REVOKED"), eq(ADMIN_ID), eq("ADMIN"), eq(TARGET_ID),
                eq("SUCCESS"), eq(CLIENT_IP), reasonCaptor.capture());

        assertThat(reasonCaptor.getAllValues())
                .contains("创建管理员账号", "ACTIVE → DISABLED", "STUDENT → ADMIN",
                        "由管理员重置一次性密码", "撤销全部登录态")
                .noneMatch(reason -> reason.contains(created.initialPassword())
                        || reason.contains(reset.initialPassword()));
    }

    private static AdminAccountRecord account(UUID userId, UserRole role, String status) {
        return new AdminAccountRecord(
                userId,
                "teacher01@example.com",
                "王老师",
                role,
                status,
                false,
                0,
                null,
                Instant.parse("2026-12-01T02:00:00Z")
        );
    }

    private static void authenticateAdmin() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ADMIN_ID.toString())
                .claim("role", UserRole.ADMIN.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.ADMIN)))));
    }
}
