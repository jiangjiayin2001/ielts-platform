package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.dto.OpsHealthComponentDto;
import com.ielts.platform.business.ops.dto.OpsHealthDto;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Service rules of the T51 operations health endpoint. */
class OpsHealthServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    private OpsMonitorRepository repository;
    private OpsHealthService service;

    @BeforeEach
    void setUp() {
        repository = mock(OpsMonitorRepository.class);
        service = new OpsHealthService(repository, new OpsMonitorProperties());
        authenticateOps();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("all three components UP gives overall UP and reports counters")
    void allComponentsUp() {
        when(repository.pingDatabase()).thenReturn(1);
        when(repository.selectLatestMigrationVersion()).thenReturn("24");
        when(repository.countSince(any())).thenReturn(5L);
        when(repository.countAll()).thenReturn(100L);
        when(repository.selectOldestCreatedAt()).thenReturn(Instant.parse("2026-12-18T00:00:00Z"));

        OpsHealthDto health = service.getHealth();

        assertThat(health.status()).isEqualTo("UP");
        assertThat(health.generatedAt()).endsWith("Z");
        assertThat(health.components()).hasSize(3);
        assertThat(health.components())
                .extracting(OpsHealthComponentDto::name)
                .containsExactly("database", "migrations", "event-writer");
        assertThat(health.components())
                .extracting(OpsHealthComponentDto::status)
                .containsExactly("UP", "UP", "UP");
        assertThat(health.components().get(0).detail()).contains("MySQL 连接正常");
        assertThat(health.components().get(1).detail()).isEqualTo("数据库结构版本 V24");
        assertThat(health.components().get(2).detail()).isEqualTo("近 24 小时收到 5 条后台消息");
        assertThat(health.counters().eventsTotal()).isEqualTo(100L);
        assertThat(health.counters().eventsToday()).isEqualTo(5L);
        assertThat(health.counters().oldestEventAt()).isEqualTo("2026-12-18T00:00:00Z");
        assertThat(health.counters().retentionDays()).isEqualTo(7);
    }

    @Test
    @DisplayName("zero events in the last 24 hours degrades event-writer and the overall status")
    void zeroRecentEventsDegradesEventWriter() {
        when(repository.pingDatabase()).thenReturn(1);
        when(repository.selectLatestMigrationVersion()).thenReturn("24");
        when(repository.countSince(any())).thenReturn(0L);
        when(repository.countAll()).thenReturn(100L);

        OpsHealthDto health = service.getHealth();

        assertThat(health.status()).isEqualTo("DEGRADED");
        OpsHealthComponentDto eventWriter = health.components().get(2);
        assertThat(eventWriter.status()).isEqualTo("DEGRADED");
        assertThat(eventWriter.detail())
                .isEqualTo("近 24 小时没有收到任何后台消息，请确认采集开关是否打开");
        assertThat(health.counters().eventsToday()).isZero();
    }

    @Test
    @DisplayName("a failing ping marks database DOWN and the overall status DOWN")
    void pingFailureMarksDatabaseDown() {
        when(repository.pingDatabase()).thenThrow(new IllegalStateException("connection refused"));
        when(repository.selectLatestMigrationVersion()).thenReturn("24");
        when(repository.countSince(any())).thenReturn(5L);
        when(repository.countAll()).thenReturn(100L);

        OpsHealthDto health = service.getHealth();

        assertThat(health.status()).isEqualTo("DOWN");
        OpsHealthComponentDto database = health.components().get(0);
        assertThat(database.status()).isEqualTo("DOWN");
        assertThat(database.detail()).isEqualTo("IllegalStateException");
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
