package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.domain.OpsErrorCodes;
import com.ielts.platform.business.ops.domain.OpsEventQuery;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.dto.OpsEventListDataDto;
import com.ielts.platform.business.ops.repository.OpsMonitorRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service rules of the T51 operations event list/detail/purge endpoints. */
class OpsEventQueryServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private OpsMonitorRepository repository;
    private AuthAuditLogger auditLogger;
    private OpsEventQueryService service;

    @BeforeEach
    void setUp() {
        repository = mock(OpsMonitorRepository.class);
        auditLogger = mock(AuthAuditLogger.class);
        OpsMonitorProperties properties = new OpsMonitorProperties();
        service = new OpsEventQueryService(repository, new ObjectMapper(), auditLogger, properties);
        authenticateOps();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("page=0 is rejected with OPS_INVALID_FILTER")
    void rejectsZeroPage() {
        assertThatThrownBy(() -> service.listEvents(null, null, null, null, null, "0", null))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER));
    }

    @Test
    @DisplayName("pageSize=0 is rejected with OPS_INVALID_FILTER")
    void rejectsZeroPageSize() {
        assertThatThrownBy(() -> service.listEvents(null, null, null, null, null, null, "0"))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER));
    }

    @Test
    @DisplayName("pageSize=101 is rejected with OPS_INVALID_FILTER")
    void rejectsPageSizeAboveHundred() {
        assertThatThrownBy(() -> service.listEvents(null, null, null, null, null, null, "101"))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER));
    }

    @Test
    @DisplayName("level=BOGUS is rejected with OPS_INVALID_FILTER")
    void rejectsUnknownLevel() {
        assertThatThrownBy(() -> service.listEvents("BOGUS", null, null, null, null, null, null))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER));
    }

    @Test
    @DisplayName("from later than to is rejected with OPS_INVALID_FILTER")
    void rejectsInvertedTimeRange() {
        assertThatThrownBy(() -> service.listEvents(
                null, null, null,
                "2026-12-25T02:00:00Z", "2026-12-25T01:00:00Z",
                null, null))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_FILTER));
    }

    @Test
    @DisplayName("a normal query maps page=3,pageSize=20 to offset 40 and page metadata")
    void mapsPageAndSizeToOffset() {
        when(repository.countEvents(any())).thenReturn(100L);
        when(repository.selectEvents(any(), anyInt(), anyLong())).thenReturn(List.of());
        when(repository.countEventsByLevel(any())).thenReturn(List.of());

        OpsEventListDataDto data = service.listEvents(
                "WARN,ERROR", "HTTP_SLOW", "submit", null, null, "3", "20");

        ArgumentCaptor<OpsEventQuery> queryCaptor = ArgumentCaptor.forClass(OpsEventQuery.class);
        verify(repository).selectEvents(queryCaptor.capture(), eq(20), eq(40L));
        OpsEventQuery query = queryCaptor.getValue();
        assertThat(query.offset()).isEqualTo(40L);
        assertThat(query.levels()).hasSize(2);
        assertThat(query.types()).hasSize(1);
        assertThat(query.keyword()).isNotBlank();
        assertThat(data.page().page()).isEqualTo(3);
        assertThat(data.page().pageSize()).isEqualTo(20);
        assertThat(data.page().total()).isEqualTo(100);
        assertThat(data.page().totalPages()).isEqualTo(5);
    }

    @Test
    @DisplayName("an unknown event id is mapped to 404 OPS_EVENT_NOT_FOUND")
    void unknownEventIdIsNotFound() {
        when(repository.selectEventById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEvent("missing"))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_EVENT_NOT_FOUND));
    }

    @Test
    @DisplayName("purging events uses the configured default retention and records one audit row")
    void purgeRecordsAudit() {
        when(repository.deleteOlderThan(any())).thenReturn(3);

        service.purgeEvents(null, "127.0.0.1");

        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(repository).deleteOlderThan(cutoffCaptor.capture());
        assertThat(cutoffCaptor.getValue()).isBefore(Instant.now());
        verify(auditLogger).record(
                eq("OPS_EVENT_PURGE"),
                eq(ACTOR_ID),
                eq("OPS"),
                isNull(),
                eq("SUCCESS"),
                eq("127.0.0.1"),
                eq("清理 7 天前的运维消息，共 3 条"));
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
