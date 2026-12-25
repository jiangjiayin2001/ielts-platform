package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeDrillFacet;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.dto.PracticeQuestionSetFacetsDto;
import com.ielts.platform.business.practice.dto.QuestionSetListDataDto;
import com.ielts.platform.business.practice.repository.PracticeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T42 service tests for the learner drill list: V20 metadata projection, filters, progress
 * aggregation (attempts / lastResult / inProgressSessionId / bestPercent), published-only
 * visibility, facets and cache mapping completeness.
 */
class PracticeDrillServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID PAPER_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID SET_ONE_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID SET_TWO_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID SET_HIDDEN_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");

    private PracticeRepository repository;
    private QuestionSetCache questionSetCache;
    private PracticeService service;

    @BeforeEach
    void setUp() {
        repository = mock(PracticeRepository.class);
        questionSetCache = mock(QuestionSetCache.class);
        service = new PracticeService(repository, new ObjectMapper(), questionSetCache);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("list exposes drill metadata and orders by test label, skill, sortOrder, title")
    void exposesMetadataAndOrdersRows() {
        QuestionSetRow reading = row(SET_TWO_ID, "Test 1 Passage 1", PracticeSkill.READING, "B1",
                "自然科学", "MEDIUM", true, 2, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Passage 1", List.of(QuestionType.TRUE_FALSE_NOT_GIVEN));
        QuestionSetRow listening = row(SET_ONE_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "A1",
                "日常生活", "EASY", true, 1, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 1", List.of(QuestionType.COMPLETION));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(reading, listening)));
        when(repository.findQuestionSetProgress(STUDENT_ID)).thenReturn(List.of());

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).hasSize(2);
        assertThat(data.items().get(0).id()).isEqualTo(SET_ONE_ID.toString());
        assertThat(data.items().get(0).title()).isEqualTo("Test 1 Part 1");
        assertThat(data.items().get(0).skill()).isEqualTo("LISTENING");
        assertThat(data.items().get(0).level()).isEqualTo("A1");
        assertThat(data.items().get(0).audioUrl()).isEqualTo("/audio/p1.wav");
        assertThat(data.items().get(0).scene()).isEqualTo("日常生活");
        assertThat(data.items().get(0).difficulty()).isEqualTo("EASY");
        assertThat(data.items().get(0).questionCount()).isEqualTo(10);
        assertThat(data.items().get(0).questionTypes()).containsExactly("COMPLETION");
        assertThat(data.items().get(0).paperId()).isEqualTo(PAPER_ID.toString());
        assertThat(data.items().get(0).paperTitle()).isEqualTo("自编模拟卷 1 · 完整一套");
        assertThat(data.items().get(0).sourceLabel()).isEqualTo("自编模拟卷 1");
        assertThat(data.items().get(0).paperTestLabel()).isEqualTo("Test 1");
        assertThat(data.items().get(0).partLabel()).isEqualTo("Part 1");
        assertThat(data.items().get(0).published()).isTrue();
        assertThat(data.items().get(0).attempts()).isZero();
        assertThat(data.items().get(0).lastResult()).isNull();
        assertThat(data.items().get(0).inProgressSessionId()).isNull();
        assertThat(data.items().get(0).bestPercent()).isNull();
        assertThat(data.items().get(1).id()).isEqualTo(SET_TWO_ID.toString());
    }

    @Test
    @DisplayName("filters by scene, questionType, sourceLabel and status=COMPLETED")
    void filtersBySceneTypeSourceAndStatus() {
        QuestionSetRow matching = row(SET_ONE_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "A1",
                "旅游", "MEDIUM", true, 1, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 1", List.of(QuestionType.COMPLETION));
        QuestionSetRow other = row(SET_TWO_ID, "Test 1 Passage 1", PracticeSkill.READING, "B1",
                "自然科学", "HARD", true, 1, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Passage 1", List.of(QuestionType.TRUE_FALSE_NOT_GIVEN));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(matching, other)));
        when(repository.findQuestionSetProgress(STUDENT_ID)).thenReturn(List.of(
                progress(UUID.randomUUID(), SET_ONE_ID, PracticeSessionStatus.SUBMITTED, 10, 6, 10,
                        "2026-12-24T08:00:00Z", "2026-12-24T08:05:00Z"),
                progress(UUID.randomUUID(), SET_TWO_ID, PracticeSessionStatus.IN_PROGRESS, 10, null, 0,
                        "2026-12-24T09:00:00Z", null)));

        QuestionSetListDataDto byScene = service.listQuestionSets(
                "LISTENING", null, null, null, "旅游", null, null);
        assertThat(byScene.items()).extracting(item -> item.id()).containsExactly(SET_ONE_ID.toString());

        QuestionSetListDataDto byType = service.listQuestionSets(
                null, null, null, "TRUE_FALSE_NOT_GIVEN", null, null, null);
        assertThat(byType.items()).extracting(item -> item.id()).containsExactly(SET_TWO_ID.toString());

        QuestionSetListDataDto bySource = service.listQuestionSets(
                null, null, "自编模拟卷 1", null, null, null, null);
        assertThat(bySource.items()).hasSize(2);

        QuestionSetListDataDto completed = service.listQuestionSets(
                null, null, null, null, null, "COMPLETED", null);
        assertThat(completed.items()).extracting(item -> item.id()).containsExactly(SET_ONE_ID.toString());

        QuestionSetListDataDto inProgress = service.listQuestionSets(
                null, null, null, null, null, "IN_PROGRESS", null);
        assertThat(inProgress.items()).extracting(item -> item.id()).containsExactly(SET_TWO_ID.toString());

        QuestionSetListDataDto notStarted = service.listQuestionSets(
                null, null, null, null, null, "NOT_STARTED", null);
        assertThat(notStarted.items()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"questionType", "sourceLabel", "status"})
    @DisplayName("unknown filter enum values fail with 400 VALIDATION_ERROR")
    void rejectsUnknownFilterValues(String filter) {
        when(questionSetCache.get()).thenReturn(Optional.of(List.of()));

        if ("questionType".equals(filter)) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.listQuestionSets(
                    null, null, null, "NOT_A_TYPE", null, null, null))
                    .isInstanceOf(com.ielts.platform.business.identity.domain.AuthException.class);
        } else if ("sourceLabel".equals(filter)) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.listQuestionSets(
                    null, null, "x".repeat(121), null, null, null, null))
                    .isInstanceOf(com.ielts.platform.business.identity.domain.AuthException.class);
        } else {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.listQuestionSets(
                    null, null, null, null, null, "DONE", null))
                    .isInstanceOf(com.ielts.platform.business.identity.domain.AuthException.class);
        }
    }

    @Test
    @DisplayName("progress fields aggregate submitted and in-progress sessions correctly")
    void aggregatesProgressFields() {
        QuestionSetRow row = row(SET_ONE_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "A1",
                "日常生活", "EASY", true, 1, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 1", List.of(QuestionType.COMPLETION));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(row)));
        UUID olderInProgress = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");
        UUID newerInProgress = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002");
        UUID latestSubmitted = UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001");
        when(repository.findQuestionSetProgress(STUDENT_ID)).thenReturn(List.of(
                progress(latestSubmitted, SET_ONE_ID, PracticeSessionStatus.SUBMITTED, 10, 3, 10,
                        "2026-12-25T01:00:00Z", "2026-12-25T01:10:00Z"),
                progress(UUID.randomUUID(), SET_ONE_ID, PracticeSessionStatus.SUBMITTED, 10, 5, 10,
                        "2026-12-24T01:00:00Z", "2026-12-24T01:10:00Z"),
                progress(olderInProgress, SET_ONE_ID, PracticeSessionStatus.IN_PROGRESS, 10, null, 0,
                        "2026-12-26T01:00:00Z", null),
                progress(newerInProgress, SET_ONE_ID, PracticeSessionStatus.IN_PROGRESS, 10, null, 0,
                        "2026-12-26T02:00:00Z", null)));

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.attempts()).isEqualTo(2);
            assertThat(item.lastResult()).isNotNull();
            assertThat(item.lastResult().correct()).isEqualTo(3);
            assertThat(item.lastResult().total()).isEqualTo(10);
            assertThat(item.lastResult().percent()).isEqualTo(30);
            assertThat(item.lastResult().submittedAt()).isEqualTo("2026-12-25T01:10:00Z");
            assertThat(item.lastResult().sessionId()).isEqualTo(latestSubmitted.toString());
            assertThat(item.inProgressSessionId()).isEqualTo(newerInProgress.toString());
            assertThat(item.bestPercent()).isEqualTo(50);
        });
    }

    @Test
    @DisplayName("attempts without gradable answers keep percent and bestPercent null")
    void nonGradableAttemptKeepsPercentNull() {
        QuestionSetRow row = row(SET_ONE_ID, "Writing Task 1", PracticeSkill.WRITING, "B2",
                null, "HARD", true, 1, null, null, null, null, null, List.of(QuestionType.ESSAY));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(row)));
        when(repository.findQuestionSetProgress(STUDENT_ID)).thenReturn(List.of(
                progress(UUID.randomUUID(), SET_ONE_ID, PracticeSessionStatus.SUBMITTED, 1, 0, 0,
                        "2026-12-25T01:00:00Z", "2026-12-25T01:10:00Z")));

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.attempts()).isEqualTo(1);
            assertThat(item.lastResult().percent()).isNull();
            assertThat(item.bestPercent()).isNull();
        });
    }

    @Test
    @DisplayName("unpublished question sets are never returned by the list or facets")
    void hidesUnpublishedSets() {
        QuestionSetRow visible = row(SET_ONE_ID, "Visible", PracticeSkill.READING, "B1",
                "人文社科", "MEDIUM", true, 1, null, null, null, null, null, List.of(QuestionType.COMPLETION));
        QuestionSetRow hidden = row(SET_HIDDEN_ID, "Hidden", PracticeSkill.READING, "B1",
                "自然科学", "HARD", false, 2, null, null, null, null, null, List.of(QuestionType.COMPLETION));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(visible, hidden)));
        when(repository.findQuestionSetProgress(STUDENT_ID)).thenReturn(List.of());

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).extracting(item -> item.id()).containsExactly(SET_ONE_ID.toString());

        PracticeQuestionSetFacetsDto facets = service.getQuestionSetFacets("READING");
        assertThat(facets.total()).isEqualTo(1);
        assertThat(facets.scenes()).extracting(PracticeDrillFacet::value).containsExactly("人文社科");
        assertThat(facets.sources()).isEmpty();
        assertThat(facets.types()).singleElement().satisfies(facet -> {
            assertThat(facet.value()).isEqualTo("COMPLETION");
            assertThat(facet.label()).isEqualTo("填空题");
            assertThat(facet.count()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("facets count published sets per source, scene and Chinese type label")
    void facetsCountAndLabel() {
        QuestionSetRow one = row(SET_ONE_ID, "Part 1", PracticeSkill.LISTENING, "A1",
                "旅游", "EASY", true, 1, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 1", List.of(QuestionType.COMPLETION, QuestionType.MATCHING));
        QuestionSetRow two = row(SET_TWO_ID, "Part 2", PracticeSkill.LISTENING, "A2",
                "旅游", "MEDIUM", true, 2, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 2", List.of(QuestionType.COMPLETION));
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(one, two)));

        PracticeQuestionSetFacetsDto facets = service.getQuestionSetFacets("LISTENING");

        assertThat(facets.total()).isEqualTo(2);
        assertThat(facets.sources()).singleElement().satisfies(facet -> {
            assertThat(facet.value()).isEqualTo("自编模拟卷 1");
            assertThat(facet.count()).isEqualTo(2);
        });
        assertThat(facets.scenes()).singleElement().satisfies(facet -> {
            assertThat(facet.value()).isEqualTo("旅游");
            assertThat(facet.count()).isEqualTo(2);
        });
        assertThat(facets.types()).hasSize(2);
        assertThat(facets.types().get(0).value()).isEqualTo("COMPLETION");
        assertThat(facets.types().get(0).label()).isEqualTo("填空题");
        assertThat(facets.types().get(0).count()).isEqualTo(2);
        assertThat(facets.types().get(1).value()).isEqualTo("MATCHING");
        assertThat(facets.types().get(1).label()).isEqualTo("匹配题");
        assertThat(facets.types().get(1).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("facets return three empty arrays and total=0 when no set matches")
    void facetsEmptyWhenNoData() {
        when(questionSetCache.get()).thenReturn(Optional.of(List.of()));

        PracticeQuestionSetFacetsDto facets = service.getQuestionSetFacets("SPEAKING");

        assertThat(facets.sources()).isEmpty();
        assertThat(facets.scenes()).isEmpty();
        assertThat(facets.types()).isEmpty();
        assertThat(facets.total()).isZero();
    }

    @Test
    @DisplayName("QuestionSetCache round-trips every V20 metadata field without loss")
    @SuppressWarnings("unchecked")
    void cacheRoundTripsV20Metadata() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(operations);
        QuestionSetCache cache = new QuestionSetCache(redis, new ObjectMapper());
        List<QuestionSetRow> rows = List.of(row(SET_ONE_ID, "Test 1 Part 1", PracticeSkill.LISTENING,
                "A1", "日常生活", "EASY", true, 3, PAPER_ID, "自编模拟卷 1 · 完整一套",
                "自编模拟卷 1", "Test 1", "Part 1", List.of(QuestionType.COMPLETION)));

        cache.put(rows);
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(operations).set(anyString(), jsonCaptor.capture(), any(Duration.class));
        when(operations.get(anyString())).thenReturn(jsonCaptor.getValue());

        List<QuestionSetRow> restored = cache.get().orElseThrow();
        assertThat(restored).containsExactlyElementsOf(rows);
        QuestionSetRow restoredRow = restored.get(0);
        assertThat(restoredRow.scene()).isEqualTo("日常生活");
        assertThat(restoredRow.difficulty()).isEqualTo("EASY");
        assertThat(restoredRow.published()).isTrue();
        assertThat(restoredRow.sortOrder()).isEqualTo(3);
        assertThat(restoredRow.paperTitle()).isEqualTo("自编模拟卷 1 · 完整一套");
        assertThat(restoredRow.sourceLabel()).isEqualTo("自编模拟卷 1");
        assertThat(restoredRow.paperTestLabel()).isEqualTo("Test 1");
        assertThat(restoredRow.questionTypes()).containsExactly(QuestionType.COMPLETION);
    }

    private static QuestionSetRow row(
            UUID id,
            String title,
            PracticeSkill skill,
            String level,
            String scene,
            String difficulty,
            boolean published,
            int sortOrder,
            UUID paperId,
            String paperTitle,
            String sourceLabel,
            String paperTestLabel,
            String partLabel,
            List<QuestionType> questionTypes
    ) {
        return new QuestionSetRow(
                id, title, skill, level, "/audio/p1.wav", 10,
                scene, difficulty, published, sortOrder,
                paperId, paperTitle, sourceLabel, paperTestLabel, partLabel, questionTypes);
    }

    private static QuestionSetProgressRow progress(
            UUID sessionId,
            UUID questionSetId,
            PracticeSessionStatus status,
            int totalQuestions,
            Integer correctCount,
            int gradableCount,
            String startedAt,
            String submittedAt
    ) {
        return new QuestionSetProgressRow(
                sessionId, questionSetId, status, totalQuestions, correctCount, gradableCount,
                Instant.parse(startedAt), submittedAt == null ? null : Instant.parse(submittedAt));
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
