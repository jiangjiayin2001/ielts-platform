package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyCatalogItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyEntryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySelectionRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 词书选择业务：目录、选择/取消、计划、入口状态与边界条件。 */
class VocabularyCatalogServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID BOOK_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID BOOK_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");

    private VocabularyRepository repository;
    private VocabularyCatalogService service;

    @BeforeEach
    void setUp() {
        repository = mock(VocabularyRepository.class);
        service = new VocabularyCatalogService(repository);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("加书会写入该书的计划并设为当前，目录里 visible/selected/active 一致")
    void addBookActivatesTheNewBook() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A)).thenReturn(Optional.empty());
        when(repository.findUserSettings(STUDENT_ID))
                .thenReturn(List.of(settings(BOOK_A, 30, 200, 0.9, true)));
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        stubStats(List.of(stat(BOOK_A, "IELTS 核心词汇", 100, 10, 3, 2)));

        VocabularyCatalogItemDto.Data data = service.addBook(
                BOOK_A.toString(), new VocabularySettingsRequest(30, 0.9, null, null, null, null));

        verify(repository).upsertSettings(any(VocabularySettingsRow.class));
        verify(repository).activateBook(STUDENT_ID, BOOK_A);
        assertThat(data.activeBookId()).isEqualTo(BOOK_A.toString());
        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).selected()).isTrue();
        assertThat(data.items().get(0).active()).isTrue();
        assertThat(data.items().get(0).newPerDay()).isEqualTo(30);
        assertThat(data.items().get(0).progress()).isEqualTo(10);
    }

    @Test
    @DisplayName("移除当前词书后，把剩下的第一本设为当前；学习记录不被触碰")
    void removeActiveBookActivatesTheNext() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A))
                .thenReturn(Optional.of(settings(BOOK_A, 30, 200, 0.9, true)));
        when(repository.findUserSettings(STUDENT_ID))
                .thenReturn(List.of(settings(BOOK_B, 10, 200, 0.85, false)));
        when(repository.findActiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_B));
        stubStats(List.of(stat(BOOK_B, "IELTS 高频词汇", 60, 4, 1, 0)));

        service.removeBook(BOOK_A.toString());

        verify(repository).removeBook(eq(STUDENT_ID), eq(BOOK_A), any());
        verify(repository).activateBook(STUDENT_ID, BOOK_B);
    }

    @Test
    @DisplayName("T72：重选曾经取消过的词书，复用原计划数字而不是回落默认值")
    void reselectArchivedBookKeepsOriginalPlan() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        // 取消过 → 常规查询看不到这一行
        when(repository.findBookSettings(STUDENT_ID, BOOK_A)).thenReturn(Optional.empty());
        // 但库里仍有归档计划，reactivate 成功
        when(repository.reactivateSettings(eq(STUDENT_ID), eq(BOOK_A), any())).thenReturn(1);
        when(repository.findActiveBookId(STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findUserSettings(STUDENT_ID))
                .thenReturn(List.of(settings(BOOK_A, 40, 120, 0.92, true)));
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        stubStats(List.of(stat(BOOK_A, "IELTS 核心词汇", 100, 10, 2, 3)));

        service.selectBooks(new VocabularySelectionRequest(List.of(BOOK_A.toString()), null));

        verify(repository).reactivateSettings(eq(STUDENT_ID), eq(BOOK_A), any());
        verify(repository, never()).upsertSettings(any());
    }

    @Test
    @DisplayName("对未选择的词书设当前会报错")
    void activateRequiresAddedBook() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activateBook(BOOK_A.toString()))
                .isInstanceOf(VocabularyException.class);
        verify(repository, never()).activateBook(eq(STUDENT_ID), any());
    }

    @Test
    @DisplayName("一次提交多本书：幂等覆盖，新书用默认计划，其余取消选择")
    void selectBooksIsIdempotentAndMultiBook() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookId(BOOK_B)).thenReturn(Optional.of(BOOK_B));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A)).thenReturn(Optional.empty());
        when(repository.findBookSettings(STUDENT_ID, BOOK_B)).thenReturn(Optional.empty());
        when(repository.findActiveBookId(STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findUserSettings(STUDENT_ID)).thenReturn(List.of());
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A, BOOK_B));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        stubStats(List.of(
                stat(BOOK_A, "IELTS 核心词汇", 100, 0, 0, 0),
                stat(BOOK_B, "IELTS 进阶词汇", 80, 0, 0, 0)));

        VocabularyCatalogItemDto.Data data = service.selectBooks(
                new VocabularySelectionRequest(
                        List.of(BOOK_A.toString(), BOOK_B.toString()), null));

        verify(repository).deselectBooksExcept(
                eq(STUDENT_ID), eq(List.of(BOOK_A, BOOK_B)), any());
        ArgumentCaptor<VocabularySettingsRow> plans =
                ArgumentCaptor.forClass(VocabularySettingsRow.class);
        verify(repository, org.mockito.Mockito.times(2)).upsertSettings(plans.capture());
        assertThat(plans.getAllValues()).allSatisfy(row ->
                assertThat(row.newPerDay()).isEqualTo(15));
        verify(repository).activateBook(STUDENT_ID, BOOK_A);
        assertThat(data.selectedBookIds())
                .containsExactly(BOOK_A.toString(), BOOK_B.toString());
    }

    @Test
    @DisplayName("activeBookId 不在提交集合里要拒绝")
    void selectBooksRejectsActiveOutsideSelection() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookId(BOOK_B)).thenReturn(Optional.of(BOOK_B));
        when(repository.findUserSettings(STUDENT_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.selectBooks(new VocabularySelectionRequest(
                List.of(BOOK_A.toString()), BOOK_B.toString())))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.PLAN_INVALID));
    }

    @Test
    @DisplayName("提交空集合 = 取消全部词书，返回 NO_BOOK 而不是 500")
    void selectBooksWithEmptySetClearsSelection() {
        when(repository.findUserSettings(STUDENT_ID)).thenReturn(List.of());
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of());
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.empty());
        stubStats(List.of(stat(BOOK_A, "IELTS 核心词汇", 100, 0, 0, 0)));

        VocabularyCatalogItemDto.Data data = service.selectBooks(
                new VocabularySelectionRequest(List.of(), null));

        verify(repository).deselectBooksExcept(eq(STUDENT_ID), eq(List.of()), any());
        verify(repository, org.mockito.Mockito.never())
                .activateBook(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        assertThat(data.state()).isEqualTo("NO_BOOK");
        assertThat(data.selectedBookIds()).isEmpty();
    }

    @Test
    @DisplayName("情况 A：没选词书时入口状态是 NO_BOOK，不生成任何任务")
    void entryWithoutBookIsNoBook() {
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of());

        VocabularyEntryDataDto entry = service.getEntry();

        assertThat(entry.state()).isEqualTo("NO_BOOK");
        assertThat(entry.selectedBookIds()).isEmpty();
        assertThat(entry.plan()).isNull();
        assertThat(entry.totals().totalWords()).isZero();
        verify(repository, never()).countNewStudyWordsInBooks(any(), any(), anyString());
    }

    @Test
    @DisplayName("情况 B：选了空词书（0 词）时状态是 BOOK_EMPTY")
    void entryWithEmptyBookIsBookEmpty() {
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A));
        when(repository.findSettings(STUDENT_ID))
                .thenReturn(Optional.of(settings(BOOK_A, 15, 200, 0.9, true)));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        when(repository.countWordsInBooks(List.of(BOOK_A))).thenReturn(0);
        when(repository.countNewStudyWordsInBooks(eq(STUDENT_ID), any(), anyString())).thenReturn(0);
        when(repository.countDueReviewsInBooks(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countMistakeWordsInBooks(eq(STUDENT_ID), any())).thenReturn(0);

        VocabularyEntryDataDto entry = service.getEntry();

        assertThat(entry.state()).isEqualTo("BOOK_EMPTY");
    }

    @Test
    @DisplayName("情况 C：全部学完且没有到期复习时状态是 ALL_DONE")
    void entryAllDone() {
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A));
        when(repository.findSettings(STUDENT_ID))
                .thenReturn(Optional.of(settings(BOOK_A, 15, 200, 0.9, true)));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        when(repository.countWordsInBooks(List.of(BOOK_A))).thenReturn(100);
        when(repository.countLearnedInBooks(STUDENT_ID, List.of(BOOK_A))).thenReturn(100);
        when(repository.countNewStudyWordsInBooks(eq(STUDENT_ID), any(), anyString())).thenReturn(0);
        when(repository.countDueReviewsInBooks(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countMistakeWordsInBooks(eq(STUDENT_ID), any())).thenReturn(0);

        VocabularyEntryDataDto entry = service.getEntry();

        assertThat(entry.state()).isEqualTo("ALL_DONE");
        assertThat(entry.totals().learned()).isEqualTo(100);
    }

    @Test
    @DisplayName("情况 E：只有新词没有到期复习，entry 仍然 READY，且新词额度按今日已学扣减")
    void entryReadyWithNewOnly() {
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A));
        when(repository.findSettings(STUDENT_ID))
                .thenReturn(Optional.of(settings(BOOK_A, 15, 200, 0.9, true)));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        when(repository.countWordsInBooks(List.of(BOOK_A))).thenReturn(500);
        when(repository.countNewStudyWordsInBooks(eq(STUDENT_ID), any(), anyString()))
                .thenReturn(492);
        when(repository.countDueReviewsInBooks(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countMistakeWordsInBooks(eq(STUDENT_ID), any())).thenReturn(0);
        when(repository.countBookDayProgress(
                eq(STUDENT_ID), eq(BOOK_A), eq("NEW"), any(), any())).thenReturn(5);

        VocabularyEntryDataDto entry = service.getEntry();

        assertThat(entry.state()).isEqualTo("READY");
        assertThat(entry.available().newWords()).isEqualTo(10);
        assertThat(entry.available().dueReviews()).isZero();
        assertThat(entry.plan().newDone()).isEqualTo(5);
    }

    @Test
    @DisplayName("情况 F：多本词书时任务范围用全部已选书去查，不只看 active 那一本")
    void entryUsesAllSelectedBooks() {
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_A, BOOK_B));
        when(repository.findSettings(STUDENT_ID))
                .thenReturn(Optional.of(settings(BOOK_A, 15, 200, 0.9, true)));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));
        when(repository.countWordsInBooks(List.of(BOOK_A, BOOK_B))).thenReturn(180);
        when(repository.countDueReviewsInBooks(eq(STUDENT_ID), eq(List.of(BOOK_A, BOOK_B)), any()))
                .thenReturn(2);
        when(repository.countNewStudyWordsInBooks(eq(STUDENT_ID), eq(List.of(BOOK_A, BOOK_B)),
                anyString())).thenReturn(180);
        when(repository.countMistakeWordsInBooks(eq(STUDENT_ID), eq(List.of(BOOK_A, BOOK_B))))
                .thenReturn(1);

        VocabularyEntryDataDto entry = service.getEntry();

        assertThat(entry.state()).isEqualTo("READY");
        assertThat(entry.available().dueReviews()).isEqualTo(2);
        assertThat(entry.available().mistakes()).isEqualTo(1);
        assertThat(entry.totals().totalWords()).isEqualTo(180);
    }

    private void stubStats(List<VocabularyBookStatRow> rows) {
        when(repository.findBookStats(eq(STUDENT_ID), any(), anyDouble())).thenReturn(rows);
    }

    private static VocabularyBookStatRow stat(
            UUID bookId, String name, int total, int learned, int mastered, int due) {
        return new VocabularyBookStatRow(
                bookId, name, "描述", "B1", "IELTS", true, null, total, learned, mastered, due);
    }

    private static VocabularySettingsRow settings(
            UUID bookId, int newPerDay, int reviewPerDay, double retention, boolean active) {
        return new VocabularySettingsRow(
                STUDENT_ID,
                bookId,
                newPerDay,
                reviewPerDay,
                retention,
                true,
                true,
                VocabularySettingsRow.SCOPE_ALL,
                active,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"));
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
