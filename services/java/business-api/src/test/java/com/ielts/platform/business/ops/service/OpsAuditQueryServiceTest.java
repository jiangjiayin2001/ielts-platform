package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.identity.domain.AuditLogQuery;
import com.ielts.platform.business.identity.domain.AuditLogRow;
import com.ielts.platform.business.identity.repository.AuditLogQueryRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.ops.domain.OpsErrorCodes;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.dto.OpsAuditListDataDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service rules of the T98 operations audit trail. */
class OpsAuditQueryServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private AuditLogQueryRepository repository;
    private OpsAuditQueryService service;

    @BeforeEach
    void setUp() {
        repository = mock(AuditLogQueryRepository.class);
        service = new OpsAuditQueryService(repository);
        authenticateOps();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("list maps rows, keeps the paging envelope and reports success/failure counts")
    void listMapsRowsAndCounts() {
        AuditLogRow row = new AuditLogRow(
                "8f1c2a4e-0000-4000-8000-000000000001",
                ACTOR_ID.toString(),
                "admin@ielts.local",
                "ADMIN",
                "ACCOUNT_CREATED",
                null,
                null,
                "SUCCESS",
                "10.0.0.1",
                "trace-1",
                "创建账号",
                LocalDateTime.of(2026, 12, 28, 7, 0, 0));
        when(repository.count(any())).thenReturn(1L);
        when(repository.select(any())).thenReturn(List.of(row));
        when(repository.countByResult(any())).thenReturn(Map.of("SUCCESS", 1L));

        OpsAuditListDataDto data = service.listAudit(
                "admin", "ACCOUNT_", "success", null, null, null, "1", "20");

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.actorEmail()).isEqualTo("admin@ielts.local");
            assertThat(item.action()).isEqualTo("ACCOUNT_CREATED");
            assertThat(item.occurredAt()).isEqualTo("2026-12-28T07:00:00Z");
            assertThat(item.note()).isEqualTo("创建账号");
        });
        assertThat(data.page().page()).isEqualTo(1);
        assertThat(data.page().pageSize()).isEqualTo(20);
        assertThat(data.page().total()).isEqualTo(1L);
        assertThat(data.page().totalPages()).isEqualTo(1);
        assertThat(data.counts().success()).isEqualTo(1L);
        assertThat(data.counts().failure()).isZero();
        assertThat(data.counts().total()).isEqualTo(1L);

        ArgumentCaptor<AuditLogQuery> captor = ArgumentCaptor.forClass(AuditLogQuery.class);
        verify(repository).select(captor.capture());
        AuditLogQuery query = captor.getValue();
        assertThat(query.actorRole()).isEqualTo("ADMIN");
        assertThat(query.result()).isEqualTo("SUCCESS");
        assertThat(query.actionPattern()).isEqualTo(LikePattern.escapeLiteral("ACCOUNT_") + "%");
        assertThat(query.offset()).isZero();
    }

    @Test
    @DisplayName("an out-of-range page returns no rows but still reports the filter counts")
    void pageBeyondTotalReturnsEmptyItems() {
        when(repository.count(any())).thenReturn(3L);
        when(repository.countByResult(any())).thenReturn(Map.of("SUCCESS", 2L, "FAILURE", 1L));

        OpsAuditListDataDto data = service.listAudit(
                null, null, null, null, null, null, "9", "20");

        assertThat(data.items()).isEmpty();
        assertThat(data.page().totalPages()).isEqualTo(1);
        assertThat(data.counts().success()).isEqualTo(2L);
        assertThat(data.counts().failure()).isEqualTo(1L);
        verify(repository, never()).select(any());
    }

    @Test
    @DisplayName("invalid filters are rejected with OPS_INVALID_FILTER")
    void invalidFiltersAreRejected() {
        assertInvalidFilter(() -> service.listAudit("GUEST", null, null, null, null, null, null, null));
        assertInvalidFilter(() -> service.listAudit(null, null, "OK", null, null, null, null, null));
        assertInvalidFilter(() -> service.listAudit(null, null, null, null, null, null, "0", null));
        assertInvalidFilter(() -> service.listAudit(null, null, null, null, null, null, null, "101"));
        assertInvalidFilter(() -> service.listAudit(null, null, null, "x".repeat(101), null, null, null, null));
        assertInvalidFilter(() -> service.listAudit(null, null, null, null, "yesterday", null, null, null));
        assertInvalidFilter(() -> service.listAudit(
                null, null, null, null,
                "2026-12-28T00:00:00Z", "2026-12-27T00:00:00Z", null, null));
        assertInvalidFilter(() -> service.listAudit(null, "a".repeat(65), null, null, null, null, null, null));
    }

    @Test
    @DisplayName("a missing audit id is reported as OPS_AUDIT_NOT_FOUND")
    void missingAuditIsNotFound() {
        when(repository.selectById("missing")).thenReturn(Optional.empty());

        OpsException notFound = catchThrowableOfType(
                () -> service.getAudit("missing"), OpsException.class);
        assertThat(notFound.code()).isEqualTo(OpsErrorCodes.OPS_AUDIT_NOT_FOUND);
        assertThat(notFound.status().value()).isEqualTo(404);

        OpsException blank = catchThrowableOfType(() -> service.getAudit("  "), OpsException.class);
        assertThat(blank.code()).isEqualTo(OpsErrorCodes.OPS_AUDIT_NOT_FOUND);
    }

    @Test
    @DisplayName("the detail endpoint returns the joined actor e-mail")
    void detailReturnsJoinedEmail() {
        AuditLogRow row = new AuditLogRow(
                "8f1c2a4e-0000-4000-8000-000000000002",
                ACTOR_ID.toString(),
                "ops@ielts.local",
                "OPS",
                "OPS_EVENT_PURGE",
                null,
                null,
                "SUCCESS",
                "10.0.0.2",
                "trace-2",
                "清理 7 天前的运维消息，共 120 条",
                LocalDateTime.of(2026, 12, 28, 8, 30, 0));
        when(repository.selectById("id-2")).thenReturn(Optional.of(row));

        assertThat(service.getAudit("id-2").actorEmail()).isEqualTo("ops@ielts.local");
        assertThat(service.getAudit("id-2").occurredAt()).isEqualTo("2026-12-28T08:30:00Z");
    }

    private static void assertInvalidFilter(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        OpsException exception = catchThrowableOfType(call, OpsException.class);
        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER);
        assertThat(exception.status().value()).isEqualTo(400);
    }

    private static void authenticateOps() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ACTOR_ID.toString())
                .claim("role", "OPS")
                .issuedAt(Instant.parse("2026-12-25T00:00:00Z"))
                .expiresAt(Instant.parse("2026-12-25T02:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.OPS)))));
    }
}
