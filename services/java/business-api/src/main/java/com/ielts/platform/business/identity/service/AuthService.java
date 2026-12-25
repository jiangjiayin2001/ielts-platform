package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.config.AccountSecurityProperties;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.domain.RefreshTokenRecord;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.dto.AuthSession;
import com.ielts.platform.business.identity.dto.AuthTokens;
import com.ielts.platform.business.identity.dto.ChangePasswordRequest;
import com.ielts.platform.business.identity.dto.LoginRequest;
import com.ielts.platform.business.identity.dto.LogoutRequest;
import com.ielts.platform.business.identity.dto.MeResponse;
import com.ielts.platform.business.identity.dto.MeUser;
import com.ielts.platform.business.identity.dto.PasswordChangedDto;
import com.ielts.platform.business.identity.dto.RefreshRequest;
import com.ielts.platform.business.identity.dto.RegisterRequest;
import com.ielts.platform.business.identity.dto.UserSummary;
import com.ielts.platform.business.identity.repository.IdentityUserRepository;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static com.ielts.platform.business.identity.domain.AuthErrorCodes.ACCOUNT_LOCKED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.EMAIL_ALREADY_EXISTS;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.INVALID_CREDENTIALS;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_ACCOUNT_LOCKED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_EMAIL_ALREADY_EXISTS;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_INVALID_CREDENTIALS;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_PASSWORD_UNCHANGED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_TOKEN_EXPIRED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_TOKEN_REVOKED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_UNAUTHORIZED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_WEAK_PASSWORD;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.PASSWORD_UNCHANGED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.TOKEN_EXPIRED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.TOKEN_REVOKED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.UNAUTHORIZED;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.WEAK_PASSWORD;

/**
 * Authentication and personal-space business logic.
 *
 * <p>Security invariants: passwords are BCrypt(cost 12), refresh plaintext is never persisted or
 * logged (only SHA-256 hex), role comes from the database, and the user id for logout/me always
 * comes from the verified Bearer identity rather than request parameters.
 */
@Service
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Duration REFRESH_TTL = Duration.ofDays(30);
    private static final DateTimeFormatter UTC_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private final IdentityUserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final AuthRateLimiter rateLimiter;
    private final AuthAuditLogger auditLogger;
    private final AccountSecurityProperties accountSecurityProperties;
    private final String dummyPasswordHash;

    public AuthService(
            IdentityUserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            AccessTokenService accessTokenService,
            AuthRateLimiter rateLimiter,
            AuthAuditLogger auditLogger,
            AccountSecurityProperties accountSecurityProperties
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.rateLimiter = rateLimiter;
        this.auditLogger = auditLogger;
        this.accountSecurityProperties = accountSecurityProperties;
        // Random throwaway hash keeps the "unknown email" branch comparable in cost to BCrypt verify.
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthSession register(RegisterRequest request, String clientIp) {
        String email = normalizeEmail(request.email());
        checkRateLimit(AuthRateLimiter.Operation.REGISTER, clientIp, email);
        PasswordPolicy.validate(request.password());
        validateTimezone(request.timezoneOrDefault());

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        UserAccount account = new UserAccount(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                UserRole.STUDENT,
                UserAccount.STATUS_ACTIVE,
                request.displayName(),
                request.timezoneOrDefault(),
                request.localeOrDefault(),
                now,
                false,
                0,
                null,
                null
        );
        try {
            UserAccount saved = userRepository.insert(account);
            AuthTokens tokens = issueTokens(saved, UUID.randomUUID(), UUID.randomUUID(), now);
            auditLogger.record("REGISTER", saved.id(), saved.role().name(), saved.id(),
                    AuditEntry.RESULT_SUCCESS, clientIp);
            return new AuthSession(
                    toUserSummary(saved),
                    tokens.accessToken(),
                    tokens.accessTokenExpiresIn(),
                    tokens.refreshToken(),
                    tokens.refreshTokenExpiresAt(),
                    false
            );
        } catch (DuplicateKeyException ex) {
            throw duplicateEmail(clientIp);
        }
    }

    public AuthSession login(LoginRequest request, String clientIp) {
        String email = normalizeEmail(request.email());
        checkRateLimit(AuthRateLimiter.Operation.LOGIN, clientIp, email);
        PasswordPolicy.validateForLogin(request.password());

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Optional<UserAccount> candidate = userRepository.findByEmail(email);
        if (candidate.isPresent()) {
            UserAccount existing = candidate.get();
            if (UserAccount.STATUS_LOCKED.equals(existing.status())) {
                Instant lockedUntil = existing.lockedUntil();
                if (lockedUntil != null && lockedUntil.isAfter(now)) {
                    auditLogger.record("LOGIN", existing.id(), null, null,
                            AuditEntry.RESULT_FAILURE, clientIp);
                    throw AuthException.of(HttpStatus.LOCKED, ACCOUNT_LOCKED, MESSAGE_ACCOUNT_LOCKED);
                }
                // Lock window elapsed: auto-unlock before checking the password.
                userRepository.unlockAccount(existing.id());
                candidate = Optional.of(new UserAccount(
                        existing.id(),
                        existing.email(),
                        existing.passwordHash(),
                        existing.role(),
                        UserAccount.STATUS_ACTIVE,
                        existing.displayName(),
                        existing.timezone(),
                        existing.locale(),
                        existing.createdAt(),
                        existing.mustChangePassword(),
                        0,
                        null,
                        existing.passwordChangedAt()
                ));
            }
        }

        String hashToCheck = candidate.map(UserAccount::passwordHash).orElse(dummyPasswordHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToCheck);
        if (candidate.isEmpty()) {
            // Unknown email never writes to users (no failed-login row to inflate).
            rateLimiter.recordFailedLogin(clientIp, email, now);
            auditLogger.record("LOGIN", null, null, null, AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, MESSAGE_INVALID_CREDENTIALS);
        }

        UserAccount user = candidate.get();
        if (!passwordMatches) {
            recordFailedPasswordAttempt(user, email, clientIp, now);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, MESSAGE_INVALID_CREDENTIALS);
        }
        if (!UserAccount.STATUS_ACTIVE.equals(user.status())) {
            rateLimiter.recordFailedLogin(clientIp, email, now);
            auditLogger.record("LOGIN", user.id(), null, null, AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, MESSAGE_INVALID_CREDENTIALS);
        }

        rateLimiter.resetFailedLogin(clientIp, email);
        if (user.failedLoginCount() > 0) {
            userRepository.resetFailedLogin(user.id());
        }
        // Successful login only: a failed login above never reaches this single UPDATE (V11).
        userRepository.updateLastLogin(user.id(), now);
        AuthTokens tokens = issueTokens(user, UUID.randomUUID(), UUID.randomUUID(), now);
        auditLogger.record("LOGIN", user.id(), user.role().name(), user.id(),
                AuditEntry.RESULT_SUCCESS, clientIp);
        return new AuthSession(
                toUserSummary(user),
                tokens.accessToken(),
                tokens.accessTokenExpiresIn(),
                tokens.refreshToken(),
                tokens.refreshTokenExpiresAt(),
                user.mustChangePassword()
        );
    }

    /** Records one wrong-password attempt and locks the account once the threshold is reached. */
    private void recordFailedPasswordAttempt(UserAccount user, String email, String clientIp, Instant now) {
        userRepository.incrementFailedLogin(user.id());
        int failedCount = user.failedLoginCount() + 1;
        if (failedCount >= accountSecurityProperties.getLockThreshold()) {
            Instant lockedUntil = now.plus(
                    Duration.ofMinutes(accountSecurityProperties.getLockDurationMinutes()));
            userRepository.lockAccount(user.id(), LocalDateTime.ofInstant(lockedUntil, ZoneOffset.UTC));
        }
        rateLimiter.recordFailedLogin(clientIp, email, now);
        auditLogger.record("LOGIN", user.id(), null, null, AuditEntry.RESULT_FAILURE, clientIp);
    }

    @Transactional
    public PasswordChangedDto changePassword(
            UUID currentUserId,
            ChangePasswordRequest request,
            String clientIp
    ) {
        UserAccount user = userRepository.findById(currentUserId)
                .orElseThrow(() -> AuthException.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, MESSAGE_UNAUTHORIZED));
        if (!passwordEncoder.matches(request.currentPassword(), user.passwordHash())) {
            // A wrong current password is not a login attempt: never touch failed_login_count.
            throw AuthException.of(HttpStatus.UNAUTHORIZED, INVALID_CREDENTIALS, MESSAGE_INVALID_CREDENTIALS);
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw AuthException.of(HttpStatus.BAD_REQUEST, PASSWORD_UNCHANGED, MESSAGE_PASSWORD_UNCHANGED);
        }
        try {
            PasswordPolicy.validate(request.newPassword());
        } catch (AuthException ex) {
            if (HttpStatus.BAD_REQUEST.equals(ex.status())) {
                throw AuthException.of(HttpStatus.BAD_REQUEST, WEAK_PASSWORD, MESSAGE_WEAK_PASSWORD);
            }
            throw ex;
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        userRepository.updatePassword(
                user.id(),
                passwordEncoder.encode(request.newPassword()),
                LocalDateTime.ofInstant(now, ZoneOffset.UTC)
        );
        refreshTokenRepository.revokeAllForUser(user.id(), now);
        auditLogger.record("PASSWORD_CHANGED", user.id(), user.role().name(), null,
                AuditEntry.RESULT_SUCCESS, clientIp);
        return new PasswordChangedDto(true);
    }

    @Transactional
    public AuthTokens refresh(RefreshRequest request, String clientIp) {
        checkRateLimit(AuthRateLimiter.Operation.REFRESH, clientIp, "");
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String tokenHash = sha256Hex(request.refreshToken());
        Optional<RefreshTokenRecord> candidate = refreshTokenRepository.findByTokenHash(tokenHash);
        if (candidate.isEmpty()) {
            auditLogger.record("REFRESH", null, null, null, AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, TOKEN_REVOKED, MESSAGE_TOKEN_REVOKED);
        }

        RefreshTokenRecord existing = candidate.get();
        if (existing.revokedAt() != null) {
            refreshTokenRepository.revokeFamily(existing.familyId(), now);
            auditLogger.record("REFRESH_REUSE", existing.userId(), null, existing.userId(),
                    AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, TOKEN_REVOKED, MESSAGE_TOKEN_REVOKED);
        }
        if (!existing.expiresAt().isAfter(now)) {
            auditLogger.record("REFRESH", existing.userId(), null, existing.userId(),
                    AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, TOKEN_EXPIRED, MESSAGE_TOKEN_EXPIRED);
        }

        UUID replacementId = UUID.randomUUID();
        int consumed = refreshTokenRepository.consume(existing.id(), tokenHash, replacementId, now);
        if (consumed != 1) {
            refreshTokenRepository.revokeFamily(existing.familyId(), now);
            auditLogger.record("REFRESH_REUSE", existing.userId(), null, existing.userId(),
                    AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, TOKEN_REVOKED, MESSAGE_TOKEN_REVOKED);
        }

        UserAccount user = userRepository.findById(existing.userId())
                .orElseThrow(() -> AuthException.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, MESSAGE_UNAUTHORIZED));
        if (!UserAccount.STATUS_ACTIVE.equals(user.status())) {
            refreshTokenRepository.revokeFamily(existing.familyId(), now);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, MESSAGE_UNAUTHORIZED);
        }

        AuthTokens tokens = issueTokens(user, existing.familyId(), replacementId, now);
        auditLogger.record("REFRESH", user.id(), user.role().name(), user.id(),
                AuditEntry.RESULT_SUCCESS, clientIp);
        return tokens;
    }

    public void logout(LogoutRequest request, UUID currentUserId, String clientIp) {
        String tokenHash = sha256Hex(request.refreshToken());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Optional<RefreshTokenRecord> candidate = refreshTokenRepository.findByTokenHash(tokenHash);
        if (candidate.isEmpty() || !currentUserId.equals(candidate.get().userId())) {
            auditLogger.record("LOGOUT", currentUserId, null, null,
                    AuditEntry.RESULT_FAILURE, clientIp);
            throw AuthException.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, MESSAGE_UNAUTHORIZED);
        }
        RefreshTokenRecord existing = candidate.get();
        refreshTokenRepository.revokeFamily(existing.familyId(), now);
        auditLogger.record("LOGOUT", currentUserId, null, existing.userId(),
                AuditEntry.RESULT_SUCCESS, clientIp);
    }

    public MeResponse me(UUID currentUserId) {
        UserAccount user = userRepository.findById(currentUserId)
                .orElseThrow(() -> AuthException.of(HttpStatus.UNAUTHORIZED, UNAUTHORIZED, MESSAGE_UNAUTHORIZED));
        return new MeResponse(new MeUser(
                user.id(),
                user.email(),
                user.displayName(),
                user.status(),
                user.role().name(),
                user.timezone(),
                user.locale(),
                formatUtc(user.createdAt())
        ));
    }

    private AuthTokens issueTokens(UserAccount user, UUID familyId, UUID refreshTokenId, Instant now) {
        String plaintext = generateRefreshToken();
        String tokenHash = sha256Hex(plaintext);
        Instant expiresAt = now.plus(REFRESH_TTL);
        refreshTokenRepository.insert(new RefreshTokenRecord(
                refreshTokenId,
                user.id(),
                tokenHash,
                familyId,
                expiresAt,
                null,
                null,
                now
        ));
        return new AuthTokens(
                accessTokenService.issue(user.id(), user.role(), now),
                (int) accessTokenService.accessTtlSeconds(),
                plaintext,
                formatUtc(expiresAt)
        );
    }

    private void checkRateLimit(AuthRateLimiter.Operation operation, String clientIp, String normalizedEmail) {
        rateLimiter.checkAndConsume(operation, clientIp, normalizedEmail, Instant.now())
                .ifPresent(retryAfter -> {
                    throw AuthException.rateLimited(retryAfter);
                });
    }

    private AuthException duplicateEmail(String clientIp) {
        auditLogger.record("REGISTER", null, null, null, AuditEntry.RESULT_FAILURE, clientIp);
        return AuthException.of(HttpStatus.CONFLICT, EMAIL_ALREADY_EXISTS, MESSAGE_EMAIL_ALREADY_EXISTS);
    }

    private static UserSummary toUserSummary(UserAccount user) {
        return new UserSummary(
                user.id(),
                user.email(),
                user.displayName(),
                user.status(),
                user.role().name(),
                formatUtc(user.createdAt())
        );
    }

    /** Shared email normalization reused by administrator account provisioning (T53b). */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void validateTimezone(String timezone) {
        try {
            ZoneId.of(timezone);
        } catch (DateTimeException ex) {
            throw AuthException.validation("timezone", "Must be a valid IANA time zone name.");
        }
    }

    private static String generateRefreshToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String plaintext) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(plaintext.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static String formatUtc(Instant instant) {
        return UTC_FORMATTER.format(instant);
    }
}
