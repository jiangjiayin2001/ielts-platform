package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.repository.PracticeRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of {@code GET /api/v1/practice/history}. The repository is mocked exactly as in
 * {@link PracticeServiceTest}, so these assertions describe the service contract (identity-derived
 * ownership, submitted-only filter, score rounding and limit normalization), while SQL ordering
 * and the LEFT JOIN title fallback live in {@code PracticeMapper.xml}.
 */
class PracticeHistoryServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private PracticeRepository repository;
    private PracticeService service;

    @BeforeEach
    void setUp() {
        repository = mock(PracticeRepository.class);
        service = new PracticeService(repository, new ObjectMapper(), mock(QuestionSetCache.class));
        authenticate(UserRole.STUDENT);
        when(repository.findSubmittedHistory(any(), anyString(), anyInt())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("history queries only the authenticated learner, never a client-supplied user id")
    void historyUsesAuthenticatedUserIdOnly() {
        when(repository.findSubmittedHistory(eq(STUDENT_ID), anyString(), eq(20)))
                .thenReturn(List.of(row(SESSION_ID, "Reading set 1", 3, 2, 120)));

        PracticeHistoryDataDto history = service.getHistory(null);

        verify(repository).findSubmittedHistory(STUDENT_ID, PracticeSessionStatus.SUBMITTED.toDatabase(), 20);
        assertThat(history.items()).hasSize(1);
        assertThat(history.items().get(0).sessionId()).isEqualTo(SESSION_ID.toString());
        assertThat(history.items().get(0).questionSetTitle()).isEqualTo("Reading set 1");
        assertThat(history.items().get(0).submittedAt()).isEqualTo("2026-12-24T08:05:00Z");
        assertThat(history.items().get(0).correctCount()).isEqualTo(2);
        assertThat(history.items().get(0).elapsedSeconds()).isEqualTo(120);
    }

    @Test
    @DisplayName("history queries the SUBMITTED status only")
    void historyQueriesSubmittedStatusOnly() {
        service.getHistory("10");

        ArgumentCaptor<String> statusCaptor = ArgumentCaptor.forClass(String.class);
        verify(repository).findSubmittedHistory(eq(STUDENT_ID), statusCaptor.capture(), eq(10));
        assertThat(statusCaptor.getValue()).isEqualTo(PracticeSessionStatus.SUBMITTED.toDatabase());
        assertThat(statusCaptor.getValue()).isNotEqualTo(PracticeSessionStatus.IN_PROGRESS.toDatabase());
    }

    @Test
    @DisplayName("scorePercent rounds to an integer and is null when totalQuestions is zero")
    void scorePercentRoundingAndZeroTotal() {
        when(repository.findSubmittedHistory(eq(STUDENT_ID), anyString(), eq(20))).thenReturn(List.of(
                row(SESSION_ID, "已下架题集", 3, 1, 45),
                row(UUID.randomUUID(), "Reading set 2", 3, 2, 60),
                row(UUID.randomUUID(), "Empty set", 0, 0, 0),
                new PracticeHistoryRow(UUID.randomUUID(), "Empty set 2", "READING",
                        Instant.parse("2026-12-24T08:00:00Z"), 0, 0, null, null),
                new PracticeHistoryRow(UUID.randomUUID(), "Missing correct count", "READING",
                        Instant.parse("2026-12-24T08:00:00Z"), 4, 4, null, null)));

        PracticeHistoryDataDto history = service.getHistory(null);

        assertThat(history.items())
                .extracting(item -> item.scorePercent())
                .containsExactly(33, 67, null, null, 0);
        assertThat(history.items().get(0).questionSetTitle()).isEqualTo("已下架题集");
    }

    @Test
    @DisplayName("limit defaults to 20, clamps values above 50, and rejects non-numeric or sub-1 values")
    void limitOutOfRangeIsNormalized() {
        for (String valid : List.of("5", "20", "50", "51", "999")) {
            service.getHistory(valid);
        }
        service.getHistory(null);
        service.getHistory("");

        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(repository, times(7)).findSubmittedHistory(eq(STUDENT_ID), anyString(), limitCaptor.capture());
        assertThat(limitCaptor.getAllValues()).containsExactly(5, 20, 50, 50, 50, 20, 20);

        for (String invalid : List.of("0", "-1", "abc", "1.5")) {
            assertThatThrownBy(() -> service.getHistory(invalid))
                    .isInstanceOf(AuthException.class)
                    .extracting(ex -> ((AuthException) ex).code())
                    .isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
        }
        verify(repository, times(7)).findSubmittedHistory(eq(STUDENT_ID), anyString(), anyInt());
    }

    @Test
    @DisplayName("default limit is 20 and an over-limit request of 500 is clamped to 50")
    void defaultLimitAndOverLimitClamp() {
        service.getHistory(null);
        service.getHistory("500");

        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(repository, times(2)).findSubmittedHistory(eq(STUDENT_ID), anyString(), limitCaptor.capture());
        assertThat(limitCaptor.getAllValues()).containsExactly(20, 50);
    }

    @Test
    @DisplayName("history preserves repository order and scorePercent is null rather than zero for an empty set")
    void historyPreservesOrderAndNullScorePercent() {
        UUID latestSessionId = UUID.fromString("66666666-6666-4666-8666-666666666666");
        UUID olderSessionId = UUID.fromString("77777777-7777-4777-8777-777777777777");
        when(repository.findSubmittedHistory(eq(STUDENT_ID), anyString(), eq(20))).thenReturn(List.of(
                new PracticeHistoryRow(latestSessionId, "Empty set", "READING",
                        Instant.parse("2026-12-24T09:00:00Z"), 0, 0, 0, 10),
                row(olderSessionId, "Reading set 2", 4, 2, 60)));

        PracticeHistoryDataDto history = service.getHistory(null);

        assertThat(history.items())
                .extracting(item -> item.sessionId())
                .containsExactly(latestSessionId.toString(), olderSessionId.toString());
        assertThat(history.items().get(0).scorePercent()).isNull();
        assertThat(history.items().get(1).scorePercent()).isEqualTo(50);
    }

    @Test
    @DisplayName("an attempt with no gradable answer reports a null scorePercent instead of 0")
    void nonGradableAttemptHasNullScorePercent() {
        when(repository.findSubmittedHistory(eq(STUDENT_ID), anyString(), eq(20))).thenReturn(List.of(
                new PracticeHistoryRow(UUID.randomUUID(), "Writing set", "WRITING",
                        Instant.parse("2026-12-24T10:00:00Z"), 1, 0, 0, 90),
                new PracticeHistoryRow(UUID.randomUUID(), "Mixed set", "READING",
                        Instant.parse("2026-12-24T10:05:00Z"), 3, 1, 1, 120)));

        PracticeHistoryDataDto history = service.getHistory(null);

        assertThat(history.items())
                .extracting(item -> item.scorePercent())
                .containsExactly(null, 100);
    }

    private static PracticeHistoryRow row(UUID sessionId, String title, int total, Integer correct, Integer elapsed) {
        return new PracticeHistoryRow(
                sessionId, title, "READING", Instant.parse("2026-12-24T08:05:00Z"), total, total, correct, elapsed);
    }

    private static void authenticate(UserRole role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", STUDENT_ID.toString())
                .claim("role", role.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)))));
    }
}
