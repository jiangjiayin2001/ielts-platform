package com.ielts.platform.business.admin.account.service;

import com.ielts.platform.business.admin.account.domain.AccountErrorCodes;
import com.ielts.platform.business.admin.account.domain.AccountStatusCounts;
import com.ielts.platform.business.admin.account.domain.AdminAccountRecord;
import com.ielts.platform.business.admin.account.domain.NewAccount;
import com.ielts.platform.business.admin.account.dto.AccountSessionsRevokedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountCountsDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountCreatedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountItemDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountListDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountPageDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountResetDataDto;
import com.ielts.platform.business.admin.account.dto.CreateAccountRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountRoleRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountStatusRequest;
import com.ielts.platform.business.admin.account.repository.AccountRepository;
import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.identity.service.AuthService;
import com.ielts.platform.business.identity.service.PasswordPolicy;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Administrator account management (T53b): {@code /api/v1/admin/accounts/**} covers the full
 * account lifecycle for STUDENT and ADMIN accounts only.
 *
 * <p>Security invariants: OPS accounts are never created, modified, listed or read through any
 * web API (every SQL query returning account data hard-filters {@code role IN ('STUDENT',
 * 'ADMIN')}); the actor always comes from the verified JWT; one-time initial passwords are
 * generated with {@link SecureRandom}, validated by the shared {@link PasswordPolicy}, stored
 * only as BCrypt(cost 12) and returned exactly once in the response, never in an audit row or
 * log; every write operation writes a success or failure audit row via {@link AuthAuditLogger}
 * with {@code actorRole = ADMIN}.
 */
@Service
public class AccountService {

    public static final String ACTION_ACCOUNT_CREATED = "ACCOUNT_CREATED";
    public static final String ACTION_ACCOUNT_STATUS_CHANGED = "ACCOUNT_STATUS_CHANGED";
    public static final String ACTION_ACCOUNT_ROLE_CHANGED = "ACCOUNT_ROLE_CHANGED";
    public static final String ACTION_ACCOUNT_PASSWORD_RESET = "ACCOUNT_PASSWORD_RESET";
    public static final String ACTION_ACCOUNT_SESSIONS_REVOKED = "ACCOUNT_SESSIONS_REVOKED";

    private static final String REASON_CREATE_ADMIN = "创建管理员账号";
    private static final String REASON_CREATE_STUDENT = "创建学员账号";
    private static final String REASON_PASSWORD_RESET = "由管理员重置一次性密码";
    private static final String REASON_SESSIONS_REVOKED = "撤销全部登录态";

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_ACTIVE = UserAccount.STATUS_ACTIVE;
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String STATUS_LOCKED = "LOCKED";
    private static final Set<String> ALL_ACCOUNT_STATUSES =
            Set.of(STATUS_PENDING, STATUS_ACTIVE, STATUS_DISABLED, STATUS_LOCKED);

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;

    private static final int INITIAL_PASSWORD_LENGTH = 16;
    private static final String UPPERCASE_CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWERCASE_CHARACTERS = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGIT_CHARACTERS = "0123456789";
    /** Symbol set restricted to characters without shell/URL escaping surprises. */
    private static final String SYMBOL_CHARACTERS = "!@#$%^&*";
    private static final String ALL_PASSWORD_CHARACTERS =
            UPPERCASE_CHARACTERS + LOWERCASE_CHARACTERS + DIGIT_CHARACTERS + SYMBOL_CHARACTERS;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AccountRepository accountRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthAuditLogger auditLogger;

    public AccountService(
            AccountRepository accountRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthAuditLogger auditLogger
    ) {
        this.accountRepository = accountRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogger = auditLogger;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminAccountListDataDto listAccounts(
            String rawRole,
            String rawStatus,
            String rawKeyword,
            Integer rawPage,
            Integer rawPageSize
    ) {
        requireAdmin();
        String role = normalizeRoleFilter(rawRole);
        List<String> statuses = parseStatuses(rawStatus);
        String keyword = normalizeKeyword(rawKeyword);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        int page = resolvePage(rawPage);
        int pageSize = resolvePageSize(rawPageSize);

        long total = accountRepository.countAccounts(role, statuses, pattern);
        long offset = (long) (page - 1) * pageSize;
        List<AdminAccountRecord> rows = total == 0 || offset >= total
                ? List.of()
                : accountRepository.findAccounts(role, statuses, pattern, pageSize, offset);
        List<AdminAccountItemDto> items = rows.stream()
                .map(AccountService::toItem)
                .toList();
        AccountStatusCounts counts = accountRepository.countAccountsByStatus(role, pattern);
        return new AdminAccountListDataDto(
                items,
                new AdminAccountPageDto(page, pageSize, total, totalPages(total, pageSize)),
                new AdminAccountCountsDto(
                        counts.pending(), counts.active(), counts.disabled(), counts.locked())
        );
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminAccountItemDto getAccount(String rawUserId) {
        requireAdmin();
        UUID userId = requireUuid(rawUserId);
        return toItem(loadAccount(userId, false));
    }

    /**
     * Provisions a STUDENT or ADMIN account with a server-generated 16-character one-time
     * initial password. The plaintext is returned once in the response and is never stored or
     * audited; only its BCrypt hash is persisted with {@code mustChangePassword = true}.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminAccountCreatedDataDto createAccount(CreateAccountRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID targetUserId = UUID.randomUUID();
        String reason = null;
        try {
            UserRole role = requireAssignableRole(request == null ? null : request.role());
            reason = role == UserRole.ADMIN ? REASON_CREATE_ADMIN : REASON_CREATE_STUDENT;
            if (request == null || request.email() == null || request.email().isBlank()) {
                throw AuthException.validation("email", "Must not be blank.");
            }
            if (request.displayName() == null || request.displayName().isBlank()) {
                throw AuthException.validation("displayName", "Must not be blank.");
            }
            String email = AuthService.normalizeEmail(request.email());
            String initialPassword = generateInitialPassword();
            PasswordPolicy.validate(initialPassword);
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            NewAccount newAccount = new NewAccount(
                    targetUserId,
                    email,
                    request.displayName(),
                    passwordEncoder.encode(initialPassword),
                    role,
                    STATUS_ACTIVE,
                    true,
                    now
            );
            try {
                accountRepository.insertAccount(newAccount);
            } catch (DuplicateKeyException ex) {
                throw AuthException.of(
                        HttpStatus.CONFLICT,
                        AuthErrorCodes.EMAIL_ALREADY_EXISTS,
                        AuthErrorCodes.MESSAGE_EMAIL_ALREADY_EXISTS
                );
            }
            AdminAccountRecord record = new AdminAccountRecord(
                    targetUserId,
                    email,
                    request.displayName(),
                    role,
                    STATUS_ACTIVE,
                    true,
                    0,
                    null,
                    now
            );
            recordAudit(ACTION_ACCOUNT_CREATED, actorUserId, targetUserId,
                    AuditEntry.RESULT_SUCCESS, clientIp, reason);
            return new AdminAccountCreatedDataDto(toItem(record), initialPassword);
        } catch (RuntimeException ex) {
            recordAudit(ACTION_ACCOUNT_CREATED, actorUserId, targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, reason);
            throw ex;
        }
    }

    /**
     * Enables or disables an account. The target row is locked with {@code SELECT ... FOR
     * UPDATE} inside the transaction, so the last-ACTIVE-ADMIN guard is evaluated against the
     * current row rather than a stale pre-check. Disabling revokes every refresh token of the
     * account in the same transaction.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminAccountItemDto updateStatus(
            String rawUserId,
            UpdateAccountStatusRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID targetUserId = parseUuid(rawUserId);
        String reason = null;
        try {
            String targetStatus = requireTargetStatus(request == null ? null : request.status());
            AdminAccountRecord target = loadAccountLocked(targetUserId);
            if (target.userId().equals(actorUserId)) {
                throw selfOperation(AccountErrorCodes.MESSAGE_ACCOUNT_SELF_STATUS);
            }
            reason = target.status() + " → " + targetStatus;
            if (STATUS_ACTIVE.equals(target.status())
                    && STATUS_DISABLED.equals(targetStatus)
                    && target.role() == UserRole.ADMIN
                    && accountRepository.countActiveAdminsExcluding(target.userId()) == 0) {
                throw lastAdminProtected();
            }
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            accountRepository.updateStatus(target.userId(), targetStatus, now);
            if (STATUS_DISABLED.equals(targetStatus)) {
                refreshTokenRepository.revokeAllForUser(target.userId(), now);
            }
            AdminAccountRecord updated = withStatus(target, targetStatus);
            recordAudit(ACTION_ACCOUNT_STATUS_CHANGED, actorUserId, target.userId(),
                    AuditEntry.RESULT_SUCCESS, clientIp, reason);
            return toItem(updated);
        } catch (RuntimeException ex) {
            recordAudit(ACTION_ACCOUNT_STATUS_CHANGED, actorUserId, targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, reason);
            throw ex;
        }
    }

    /**
     * Promotes or demotes an account between STUDENT and ADMIN. Re-requesting the current role
     * is an idempotent 200 with no write and no audit row. Changing the role revokes every
     * refresh token so tokens carrying the old role cannot continue to be used.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminAccountItemDto updateRole(
            String rawUserId,
            UpdateAccountRoleRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID targetUserId = parseUuid(rawUserId);
        String reason = null;
        try {
            UserRole newRole = requireAssignableRole(request == null ? null : request.role());
            AdminAccountRecord target = loadAccountLocked(targetUserId);
            if (target.userId().equals(actorUserId)) {
                throw selfOperation(AccountErrorCodes.MESSAGE_ACCOUNT_SELF_OPERATION);
            }
            if (target.role() == newRole) {
                return toItem(target);
            }
            reason = target.role().name() + " → " + newRole.name();
            if (target.role() == UserRole.ADMIN
                    && STATUS_ACTIVE.equals(target.status())
                    && newRole == UserRole.STUDENT
                    && accountRepository.countActiveAdminsExcluding(target.userId()) == 0) {
                throw lastAdminProtected();
            }
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            accountRepository.updateRole(target.userId(), newRole, now);
            refreshTokenRepository.revokeAllForUser(target.userId(), now);
            AdminAccountRecord updated = withRole(target, newRole);
            recordAudit(ACTION_ACCOUNT_ROLE_CHANGED, actorUserId, target.userId(),
                    AuditEntry.RESULT_SUCCESS, clientIp, reason);
            return toItem(updated);
        } catch (RuntimeException ex) {
            recordAudit(ACTION_ACCOUNT_ROLE_CHANGED, actorUserId, targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, reason);
            throw ex;
        }
    }

    /**
     * Replaces the password with a new one-time 16-character password, sets
     * {@code mustChangePassword = 1} and revokes every refresh token. The password never enters
     * the audit row.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminAccountResetDataDto resetPassword(String rawUserId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID targetUserId = parseUuid(rawUserId);
        try {
            AdminAccountRecord target = loadAccountLocked(targetUserId);
            if (target.userId().equals(actorUserId)) {
                throw selfOperation(AccountErrorCodes.MESSAGE_ACCOUNT_SELF_OPERATION);
            }
            String initialPassword = generateInitialPassword();
            PasswordPolicy.validate(initialPassword);
            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            accountRepository.resetPassword(
                    target.userId(), passwordEncoder.encode(initialPassword), now);
            refreshTokenRepository.revokeAllForUser(target.userId(), now);
            AdminAccountRecord updated = new AdminAccountRecord(
                    target.userId(),
                    target.email(),
                    target.displayName(),
                    target.role(),
                    target.status(),
                    true,
                    target.failedLoginCount(),
                    target.lockedUntil(),
                    target.createdAt()
            );
            recordAudit(ACTION_ACCOUNT_PASSWORD_RESET, actorUserId, target.userId(),
                    AuditEntry.RESULT_SUCCESS, clientIp, REASON_PASSWORD_RESET);
            return new AdminAccountResetDataDto(toItem(updated), initialPassword);
        } catch (RuntimeException ex) {
            recordAudit(ACTION_ACCOUNT_PASSWORD_RESET, actorUserId, targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, REASON_PASSWORD_RESET);
            throw ex;
        }
    }

    /** Revokes every refresh token of the account; reports success even for zero live tokens. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AccountSessionsRevokedDataDto revokeSessions(String rawUserId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID targetUserId = parseUuid(rawUserId);
        try {
            AdminAccountRecord target = loadAccountLocked(targetUserId);
            if (target.userId().equals(actorUserId)) {
                throw selfOperation(AccountErrorCodes.MESSAGE_ACCOUNT_SELF_OPERATION);
            }
            refreshTokenRepository.revokeAllForUser(
                    target.userId(), Instant.now().truncatedTo(ChronoUnit.MILLIS));
            recordAudit(ACTION_ACCOUNT_SESSIONS_REVOKED, actorUserId, target.userId(),
                    AuditEntry.RESULT_SUCCESS, clientIp, REASON_SESSIONS_REVOKED);
            return new AccountSessionsRevokedDataDto(true);
        } catch (RuntimeException ex) {
            recordAudit(ACTION_ACCOUNT_SESSIONS_REVOKED, actorUserId, targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, REASON_SESSIONS_REVOKED);
            throw ex;
        }
    }

    // --- account loading ---

    /**
     * Loads a manageable account. A missing id is 404 ACCOUNT_NOT_FOUND; an id that resolves to
     * an OPS account (never returned by the hard-filtered account query) is 403
     * ACCOUNT_NOT_MANAGEABLE.
     */
    private AdminAccountRecord loadAccount(UUID userId, boolean lock) {
        Optional<AdminAccountRecord> account = lock
                ? accountRepository.lockAccount(userId)
                : accountRepository.findAccount(userId);
        if (account.isPresent()) {
            return account.get();
        }
        if (accountRepository.existsOpsAccount(userId)) {
            throw notManageable();
        }
        throw accountNotFound();
    }

    private AdminAccountRecord loadAccountLocked(UUID targetUserId) {
        if (targetUserId == null) {
            throw AuthException.validation("userId", "Must be a valid UUID.");
        }
        return loadAccount(targetUserId, true);
    }

    // --- DTO mapping ---

    private static AdminAccountItemDto toItem(AdminAccountRecord record) {
        return new AdminAccountItemDto(
                record.userId().toString(),
                record.email(),
                record.displayName(),
                record.role().name(),
                record.status(),
                record.mustChangePassword(),
                record.failedLoginCount(),
                formatUtc(record.lockedUntil()),
                formatUtc(record.createdAt()),
                null
        );
    }

    private static AdminAccountRecord withStatus(AdminAccountRecord record, String status) {
        return new AdminAccountRecord(
                record.userId(),
                record.email(),
                record.displayName(),
                record.role(),
                status,
                record.mustChangePassword(),
                record.failedLoginCount(),
                record.lockedUntil(),
                record.createdAt()
        );
    }

    private static AdminAccountRecord withRole(AdminAccountRecord record, UserRole role) {
        return new AdminAccountRecord(
                record.userId(),
                record.email(),
                record.displayName(),
                role,
                record.status(),
                record.mustChangePassword(),
                record.failedLoginCount(),
                record.lockedUntil(),
                record.createdAt()
        );
    }

    // --- input normalization and validation ---

    private static String normalizeRoleFilter(String rawRole) {
        String value = trimToNull(rawRole);
        if (value == null) {
            return null;
        }
        if (UserRole.STUDENT.name().equals(value) || UserRole.ADMIN.name().equals(value)) {
            return value;
        }
        throw roleNotAllowed();
    }

    private static UserRole requireAssignableRole(String rawRole) {
        String value = trimToNull(rawRole);
        if (UserRole.STUDENT.name().equals(value)) {
            return UserRole.STUDENT;
        }
        if (UserRole.ADMIN.name().equals(value)) {
            return UserRole.ADMIN;
        }
        throw roleNotAllowed();
    }

    private static String requireTargetStatus(String rawStatus) {
        String value = trimToNull(rawStatus);
        if (STATUS_ACTIVE.equals(value) || STATUS_DISABLED.equals(value)) {
            return value;
        }
        throw AdminException.of(
                HttpStatus.BAD_REQUEST,
                AccountErrorCodes.ACCOUNT_STATUS_NOT_ALLOWED,
                AccountErrorCodes.MESSAGE_ACCOUNT_STATUS_NOT_ALLOWED
        );
    }

    private static List<String> parseStatuses(String rawStatus) {
        String value = trimToNull(rawStatus);
        if (value == null) {
            return List.of();
        }
        LinkedHashSet<String> statuses = new LinkedHashSet<>();
        for (String part : value.split(",", -1)) {
            String candidate = part.strip();
            if (candidate.isEmpty()) {
                continue;
            }
            if (!ALL_ACCOUNT_STATUSES.contains(candidate)) {
                throw AuthException.validation(
                        "status", "Must be one or more of PENDING, ACTIVE, DISABLED, LOCKED.");
            }
            statuses.add(candidate);
        }
        return List.copyOf(statuses);
    }

    private static String normalizeKeyword(String rawKeyword) {
        String keyword = trimToNull(rawKeyword);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static int resolvePage(Integer rawPage) {
        if (rawPage == null) {
            return DEFAULT_PAGE;
        }
        if (rawPage < 1) {
            throw AuthException.validation("page", "Must be at least 1.");
        }
        return rawPage;
    }

    private static int resolvePageSize(Integer rawPageSize) {
        if (rawPageSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawPageSize < 1 || rawPageSize > MAX_PAGE_SIZE) {
            throw AuthException.validation("pageSize", "Must be between 1 and 100.");
        }
        return rawPageSize;
    }

    private static int totalPages(long total, int pageSize) {
        if (total <= 0) {
            return 0;
        }
        return (int) ((total + pageSize - 1) / pageSize);
    }

    // --- one-time password generation ---

    /**
     * Generates a 16-character password guaranteed to contain at least one uppercase letter,
     * one lowercase letter, one digit and one symbol from {@code !@#$%^&*}, shuffled with
     * {@link SecureRandom}. Callers re-check it against the shared {@link PasswordPolicy}.
     */
    static String generateInitialPassword() {
        char[] characters = new char[INITIAL_PASSWORD_LENGTH];
        characters[0] = randomCharacter(UPPERCASE_CHARACTERS);
        characters[1] = randomCharacter(LOWERCASE_CHARACTERS);
        characters[2] = randomCharacter(DIGIT_CHARACTERS);
        characters[3] = randomCharacter(SYMBOL_CHARACTERS);
        for (int i = 4; i < characters.length; i++) {
            characters[i] = randomCharacter(ALL_PASSWORD_CHARACTERS);
        }
        for (int i = characters.length - 1; i > 0; i--) {
            int j = SECURE_RANDOM.nextInt(i + 1);
            char swap = characters[i];
            characters[i] = characters[j];
            characters[j] = swap;
        }
        return new String(characters);
    }

    private static char randomCharacter(String alphabet) {
        return alphabet.charAt(SECURE_RANDOM.nextInt(alphabet.length()));
    }

    // --- errors and audit ---

    private void recordAudit(
            String action,
            UUID actorUserId,
            UUID targetUserId,
            String result,
            String clientIp,
            String reason
    ) {
        auditLogger.record(
                action,
                actorUserId,
                UserRole.ADMIN.name(),
                targetUserId,
                result,
                clientIp,
                reason
        );
    }

    private static UUID requireUuid(String rawId) {
        UUID parsed = parseUuid(rawId);
        if (parsed == null) {
            throw AuthException.validation("userId", "Must be a valid UUID.");
        }
        return parsed;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || !UUID_PATTERN.matcher(raw).matches()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID requireAdmin() {
        CurrentUser.requireAdmin();
        return CurrentUser.requireUserId();
    }

    private static AdminException accountNotFound() {
        return AdminException.of(
                HttpStatus.NOT_FOUND,
                AccountErrorCodes.ACCOUNT_NOT_FOUND,
                AccountErrorCodes.MESSAGE_ACCOUNT_NOT_FOUND
        );
    }

    private static AdminException notManageable() {
        return AdminException.of(
                HttpStatus.FORBIDDEN,
                AccountErrorCodes.ACCOUNT_NOT_MANAGEABLE,
                AccountErrorCodes.MESSAGE_ACCOUNT_NOT_MANAGEABLE
        );
    }

    private static AdminException roleNotAllowed() {
        return AdminException.of(
                HttpStatus.BAD_REQUEST,
                AccountErrorCodes.ACCOUNT_ROLE_NOT_ALLOWED,
                AccountErrorCodes.MESSAGE_ACCOUNT_ROLE_NOT_ALLOWED
        );
    }

    private static AdminException selfOperation(String message) {
        return AdminException.of(
                HttpStatus.FORBIDDEN,
                AccountErrorCodes.ACCOUNT_SELF_OPERATION,
                message
        );
    }

    private static AdminException lastAdminProtected() {
        return AdminException.of(
                HttpStatus.CONFLICT,
                AccountErrorCodes.LAST_ADMIN_PROTECTED,
                AccountErrorCodes.MESSAGE_LAST_ADMIN_PROTECTED
        );
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
