package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.ops.domain.OpsErrorCodes;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.domain.OpsHourlyRow;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.domain.OpsTotalsRow;
import com.ielts.platform.business.ops.dto.OpsMetricsDto;
import com.ielts.platform.business.ops.repository.OpsMonitorRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Service rules of the T51 operations metrics endpoint. */
class OpsMetricsServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final DateTimeFormatter SQL_BUCKET =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private OpsMonitorRepository repository;
    private OpsMetricsService service;

    @BeforeEach
    void setUp() {
        repository = mock(OpsMonitorRepository.class);
        service = new OpsMetricsService(repository);
        authenticateOps();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("empty data reports zeros, all three levels and windowHours empty buckets")
    void emptyDataReportsZeros() {
        stubEmpty();

        OpsMetricsDto metrics = service.getMetrics("24");

        assertThat(metrics.windowHours()).isEqualTo(24);
        assertThat(metrics.generatedAt()).endsWith("Z");
        assertThat(metrics.totals().requests()).isZero();
        assertThat(metrics.totals().errors()).isZero();
        assertThat(metrics.totals().errorRate()).isEqualTo(0.0);
        assertThat(metrics.totals().slowRequests()).isZero();
        assertThat(metrics.totals().avgDurationMs()).isZero();
        assertThat(metrics.totals().p95DurationMs()).isZero();
        assertThat(metrics.levels())
                .extracting(item -> item.level())
                .containsExactly("INFO", "WARN", "ERROR");
        assertThat(metrics.levels()).allSatisfy(item -> assertThat(item.count()).isZero());
        assertThat(metrics.eventTypeCounts())
                .extracting(item -> item.eventType())
                .containsExactly(
                        "HTTP_REQUEST", "HTTP_SLOW", "HTTP_CLIENT_ERROR", "HTTP_SERVER_ERROR");
        assertThat(metrics.series()).hasSize(24);
        assertThat(metrics.series()).allSatisfy(point -> {
            assertThat(point.requests()).isZero();
            assertThat(point.errors()).isZero();
            assertThat(point.avgDurationMs()).isZero();
            assertThat(point.bucketStart()).endsWith(":00:00Z");
        });
        assertThat(metrics.slowestPaths()).isEmpty();
        assertThat(metrics.errorPaths()).isEmpty();
    }

    @Test
    @DisplayName("12 errors out of 1234 requests gives errorRate 0.0097")
    void errorRateIsRoundedToFourDecimals() {
        stubEmpty();
        when(repository.selectTotals(any())).thenReturn(new OpsTotalsRow(1234, 12, 34, 88));
        when(repository.selectP95Duration(any())).thenReturn(420);
        when(repository.countEventsByLevel(any())).thenReturn(List.of(
                new OpsLevelCountRow("INFO", 1200),
                new OpsLevelCountRow("WARN", 22),
                new OpsLevelCountRow("ERROR", 12)));

        OpsMetricsDto metrics = service.getMetrics("24");

        assertThat(metrics.totals().requests()).isEqualTo(1234);
        assertThat(metrics.totals().errors()).isEqualTo(12);
        assertThat(metrics.totals().errorRate()).isEqualTo(0.0097);
        assertThat(metrics.totals().slowRequests()).isEqualTo(34);
        assertThat(metrics.totals().avgDurationMs()).isEqualTo(88);
        assertThat(metrics.totals().p95DurationMs()).isEqualTo(420);
        assertThat(metrics.levels())
                .extracting(item -> item.count())
                .containsExactly(1200L, 22L, 12L);
    }

    @Test
    @DisplayName("a single returned bucket still produces windowHours series points with zero fill")
    void seriesFillsMissingBuckets() {
        stubEmpty();
        Instant currentHour = Instant.now().truncatedTo(ChronoUnit.HOURS);
        when(repository.selectHourlySeries(any())).thenReturn(List.of(
                new OpsHourlyRow(SQL_BUCKET.format(currentHour), 5, 1, 90)));

        OpsMetricsDto metrics = service.getMetrics("24");

        assertThat(metrics.series()).hasSize(24);
        assertThat(metrics.series().get(0).requests()).isZero();
        assertThat(metrics.series().get(0).avgDurationMs()).isZero();
        var last = metrics.series().get(metrics.series().size() - 1);
        assertThat(last.bucketStart()).isEqualTo(UTC_SECONDS.format(currentHour));
        assertThat(last.requests()).isEqualTo(5);
        assertThat(last.errors()).isEqualTo(1);
        assertThat(last.avgDurationMs()).isEqualTo(90);
    }

    @Test
    @DisplayName("windowHours outside 1..168 is rejected with OPS_INVALID_WINDOW")
    void rejectsOutOfRangeWindow() {
        assertThatThrownBy(() -> service.getMetrics("0"))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_WINDOW));
        assertThatThrownBy(() -> service.getMetrics("169"))
                .isInstanceOfSatisfying(OpsException.class,
                        ex -> assertThat(ex.code()).isEqualTo(OpsErrorCodes.OPS_INVALID_WINDOW));
    }

    private void stubEmpty() {
        when(repository.selectTotals(any())).thenReturn(new OpsTotalsRow(0, 0, 0, 0));
        when(repository.selectP95Duration(any())).thenReturn(null);
        when(repository.countEventsByLevel(any())).thenReturn(List.of());
        when(repository.countEventsByType(any())).thenReturn(List.of());
        when(repository.selectHourlySeries(any())).thenReturn(List.of());
        when(repository.selectSlowestPaths(any(), anyInt())).thenReturn(List.of());
        when(repository.selectErrorPaths(any(), anyInt())).thenReturn(List.of());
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
