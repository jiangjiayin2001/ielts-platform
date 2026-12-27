package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookItemDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of the learner vocabulary slice: favorites are idempotent and ownership-scoped, the
 * notebook merges folder names and word detail fields, and folder names are validated. The legacy
 * stage-based SRS endpoints (today/review/progress) were retired in T79. Persistence is mocked; SQL
 * lives in {@code mappers/vocabulary/VocabularyMapper.xml}.
 */
class VocabularyServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID DUE_WORD_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID NEW_WORD_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID FAVORITE_ID = UUID.fromString("66666666-6666-4666-8666-666666666666");

    private VocabularyRepository repository;
    private VocabularyService service;

    @BeforeEach
    void setUp() {
        repository = mock(VocabularyRepository.class);
        service = new VocabularyService(repository);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("an ADMIN token cannot use the student vocabulary API")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(() -> service.addFavorite(
                new VocabularyFavoriteRequest(NEW_WORD_ID.toString(), null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.removeFavorite(NEW_WORD_ID.toString()))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getFavorites(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getNotebook(null, null)).isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).insertFavoriteIfAbsent(any());
        verify(repository, never()).findNotebook(any(), anyInt(), any(), anyBoolean());
    }

    @Test
    @DisplayName("favorite is idempotent: an existing row is returned unchanged with same id")
    void favoriteIsIdempotent() {
        when(repository.findWord(NEW_WORD_ID)).thenReturn(Optional.of(wordRow(NEW_WORD_ID, "benefit", "B2")));
        when(repository.findFavorite(STUDENT_ID, NEW_WORD_ID)).thenReturn(Optional.empty());

        VocabularyFavoriteDto first = service.addFavorite(
                new VocabularyFavoriteRequest(NEW_WORD_ID.toString(), "重点复习"));

        ArgumentCaptor<VocabularyFavoriteRow> captor = ArgumentCaptor.forClass(VocabularyFavoriteRow.class);
        verify(repository).insertFavoriteIfAbsent(captor.capture());
        VocabularyFavoriteRow inserted = captor.getValue();
        assertThat(inserted.userId()).isEqualTo(STUDENT_ID);
        assertThat(inserted.wordId()).isEqualTo(NEW_WORD_ID);
        assertThat(inserted.note()).isEqualTo("重点复习");
        assertThat(first.id()).isEqualTo(inserted.id().toString());
        assertThat(first.wordId()).isEqualTo(NEW_WORD_ID.toString());
        assertThat(first.note()).isEqualTo("重点复习");
        assertThat(first.createdAt()).endsWith("Z");

        VocabularyFavoriteRow existing = new VocabularyFavoriteRow(
                FAVORITE_ID, STUDENT_ID, NEW_WORD_ID, "重点复习",
                Instant.parse("2026-12-24T08:00:00Z"));
        when(repository.findFavorite(STUDENT_ID, NEW_WORD_ID)).thenReturn(Optional.of(existing));

        VocabularyFavoriteDto second = service.addFavorite(
                new VocabularyFavoriteRequest(NEW_WORD_ID.toString(), "改过的备注"));

        assertThat(second.id()).isEqualTo(FAVORITE_ID.toString());
        assertThat(second.note()).isEqualTo("重点复习");
        assertThat(second.createdAt()).isEqualTo("2026-12-24T08:00:00Z");
        verify(repository, times(1)).insertFavoriteIfAbsent(any());
    }

    @Test
    @DisplayName("favorite validates the word, the id and the note length")
    void favoriteValidatesInput() {
        assertThatThrownBy(() -> service.addFavorite(
                new VocabularyFavoriteRequest("not-a-uuid", null)))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("wordId"));

        assertThatThrownBy(() -> service.addFavorite(
                new VocabularyFavoriteRequest(NEW_WORD_ID.toString(), "x".repeat(201))))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("note"));

        when(repository.findWord(NEW_WORD_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.addFavorite(
                new VocabularyFavoriteRequest(NEW_WORD_ID.toString(), null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.WORD_NOT_FOUND));
        verify(repository, never()).insertFavoriteIfAbsent(any());
    }

    @Test
    @DisplayName("removing a favorite is idempotent and always scoped to the caller")
    void removeFavoriteIsIdempotent() {
        service.removeFavorite(NEW_WORD_ID.toString());
        service.removeFavorite(NEW_WORD_ID.toString());

        verify(repository, times(2)).deleteFavorite(STUDENT_ID, NEW_WORD_ID);
        assertThatThrownBy(() -> service.removeFavorite("bad-id"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("wordId"));
    }

    @Test
    @DisplayName("favorites list defaults to 50, clamps to 100 and maps fields")
    void favoritesListLimitsAndMaps() {
        when(repository.findFavorites(STUDENT_ID, 50)).thenReturn(List.of(favoriteItemRow()));
        when(repository.countFavorites(STUDENT_ID)).thenReturn(3);

        VocabularyFavoriteListDataDto data = service.getFavorites(null);

        assertThat(data.total()).isEqualTo(3);
        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).wordId()).isEqualTo(DUE_WORD_ID.toString());
        assertThat(data.items().get(0).meaningZh()).isEqualTo("可持续的");
        assertThat(data.items().get(0).note()).isEqualTo("写作常用");
        assertThat(data.items().get(0).createdAt()).isEqualTo("2026-12-24T08:00:00Z");

        when(repository.findFavorites(STUDENT_ID, 100)).thenReturn(List.of());
        service.getFavorites("500");
        verify(repository).findFavorites(STUDENT_ID, 100);

        assertThatThrownBy(() -> service.getFavorites("0")).isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> service.getFavorites("abc")).isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("notebook defaults to 100, clamps to 200 and maps source and time")
    void notebookLimitsAndMaps() {
        when(repository.findNotebook(STUDENT_ID, 100, null, false)).thenReturn(List.of(
                notebookRow(DUE_WORD_ID, "sustainable", "FAVORITE", "2026-12-24T09:00:00Z"),
                notebookRow(NEW_WORD_ID, "benefit", "FAVORITE", "2026-12-24T08:30:00Z")));
        when(repository.countNotebook(STUDENT_ID, null, false)).thenReturn(2);

        VocabularyNotebookDataDto data = service.getNotebook(null, null);

        assertThat(data.total()).isEqualTo(2);
        assertThat(data.items()).extracting(item -> item.source())
                .containsExactly("FAVORITE", "FAVORITE");
        assertThat(data.items().get(0).lastReviewedAt()).isEqualTo("2026-12-24T09:00:00Z");
        assertThat(data.items().get(1).lastReviewedAt()).isEqualTo("2026-12-24T08:30:00Z");

        // 生词本展开行要展示的解析字段必须原样透出，标签按逗号拆成数组。
        VocabularyNotebookItemDto first = data.items().get(0);
        assertThat(first.partOfSpeech()).isEqualTo("n.");
        assertThat(first.phoneticUk()).isEqualTo("/ˈbenɪfɪt/");
        assertThat(first.audioUkUrl()).isEqualTo("/audio/uk/benefit.mp3");
        assertThat(first.illustrationUrl()).isEqualTo("/illustrations/1f6eb.svg");
        assertThat(first.cefr()).isEqualTo("B1");
        assertThat(first.topic()).isEqualTo("HEALTH");
        assertThat(first.topicLabel()).isEqualTo("健康");
        assertThat(first.tags()).containsExactly("health", "writing");

        when(repository.findNotebook(STUDENT_ID, 200, null, false)).thenReturn(List.of());
        service.getNotebook("500", null);
        verify(repository).findNotebook(STUDENT_ID, 200, null, false);

        assertThatThrownBy(() -> service.getNotebook("0", null)).isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> service.getNotebook("abc", null)).isInstanceOf(AuthException.class);
    }

    // --- fixtures ---

    private static VocabularyFavoriteItemRow favoriteItemRow() {
        return new VocabularyFavoriteItemRow(
                DUE_WORD_ID,
                "sustainable",
                "/səˈsteɪnəbl/",
                "可持续的",
                "able to continue without exhausting resources",
                "写作常用",
                Instant.parse("2026-12-24T08:00:00Z"));
    }

    private static VocabularyNotebookRow notebookRow(
            UUID wordId,
            String word,
            String source,
            String lastReviewedAt
    ) {
        return new VocabularyNotebookRow(
                wordId,
                word,
                "/ˈbenɪfɪt/",
                "益处",
                "an advantage or profit",
                "benefit from",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "n.",
                "/ˈbenɪfɪt/",
                "/ˈbenɪfɪt/",
                "/audio/uk/benefit.mp3",
                "/audio/us/benefit.mp3",
                "/illustrations/1f6eb.svg",
                "B1",
                "HEALTH",
                "health,writing",
                source,
                Instant.parse(lastReviewedAt),
                Instant.parse(lastReviewedAt),
                null,
                null,
                null,
                null);
    }

    private static VocabularyWordRow wordRow(UUID id, String word, String level) {
        return new VocabularyWordRow(
                id,
                word,
                "/ˈbenɪfɪt/",
                "n.",
                "益处",
                "an advantage or profit",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "health",
                level,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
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
