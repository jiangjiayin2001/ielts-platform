package com.ielts.platform.business.admin.vocabulary.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyWordDto;
import com.ielts.platform.business.admin.vocabulary.dto.UpdateVocabularyWordRequest;
import com.ielts.platform.business.admin.vocabulary.repository.AdminVocabularyRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of administrator word-book management: book CRUD with audit rows, default sort
 * order, duplicate / last-book conflicts, and editing which books a word belongs to.
 */
class AdminVocabularyBookServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID BOOK_A = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID BOOK_B = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID WORD_ID = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final String CLIENT_IP = "203.0.113.9";

    private AdminVocabularyRepository repository;
    private VocabularyRepository vocabularyRepository;
    private AuditLogRepository auditLogRepository;
    private AdminVocabularyService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminVocabularyRepository.class);
        vocabularyRepository = mock(VocabularyRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        service = new AdminVocabularyService(repository, vocabularyRepository, auditLogRepository);
        authenticateAdmin();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("listBooks returns the persisted metadata instead of hard-coded defaults")
    void listsPersistedBookMetadata() {
        when(repository.findAllBooks()).thenReturn(List.of(
                book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040),
                book(BOOK_B, "book-1a2b", "雅思写作高频词", 140, false, 0)));

        AdminBookListDataDto data = service.listBooks();

        assertThat(data.items()).hasSize(2);
        AdminBookDto first = data.items().get(0);
        assertThat(first.bookId()).isEqualTo(BOOK_A.toString());
        assertThat(first.slug()).isEqualTo("ielts-ecdict-a1b2");
        assertThat(first.source()).isEqualTo("ECDICT 开源词典（MIT）");
        assertThat(first.sortOrder()).isEqualTo(100);
        assertThat(first.wordCount()).isEqualTo(5040);
        assertThat(first.builtIn()).isTrue();
        assertThat(first.createdAt()).isEqualTo("2026-01-01T00:00:00Z");
        AdminBookDto second = data.items().get(1);
        assertThat(second.builtIn()).isFalse();
        assertThat(second.sortOrder()).isEqualTo(140);
    }

    @Test
    @DisplayName("createBook appends after the last book, derives an ASCII slug and writes an audit row")
    void createsBookWithNextSortOrder() {
        when(repository.findAllBooks()).thenReturn(List.of(book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库", 100, true, 5040)));
        when(repository.findMaxSortOrder()).thenReturn(Optional.of(100));
        when(repository.bookSlugExists(any())).thenReturn(false);

        AdminBookDto created = service.createBook(
                new AdminBookRequest("  IELTS Writing 500  ", " 写作高频词 ", "toefl", " B2 ", " Ashore 自建 ", null),
                CLIENT_IP);

        ArgumentCaptor<VocabularyBookDetailRow> captor = ArgumentCaptor.forClass(VocabularyBookDetailRow.class);
        verify(repository).createBook(captor.capture());
        VocabularyBookDetailRow stored = captor.getValue();
        assertThat(stored.name()).isEqualTo("IELTS Writing 500");
        assertThat(stored.description()).isEqualTo("写作高频词");
        assertThat(stored.examType()).isEqualTo("TOEFL");
        assertThat(created.examType()).isEqualTo("TOEFL");
        assertThat(stored.level()).isEqualTo("B2");
        assertThat(stored.source()).isEqualTo("Ashore 自建");
        assertThat(stored.sortOrder()).isEqualTo(110);
        assertThat(stored.builtIn()).isFalse();
        assertThat(stored.slug()).startsWith("ielts-writing-500-");
        assertThat(created.bookId()).isEqualTo(stored.id().toString());
        assertThat(created.wordCount()).isZero();

        ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AdminVocabularyService.ACTION_BOOK_CREATE);
        assertThat(audit.getValue().note()).contains(stored.id().toString());
    }

    @Test
    @DisplayName("createBook uses a book-<id> slug when the name has no ASCII letters")
    void createsSlugForChineseOnlyName() {
        when(repository.findAllBooks()).thenReturn(List.of());
        when(repository.findMaxSortOrder()).thenReturn(Optional.empty());
        when(repository.bookSlugExists(any())).thenReturn(false);

        AdminBookDto created = service.createBook(new AdminBookRequest("雅思听力场景词", null, null, null, null, null), CLIENT_IP);

        assertThat(created.slug()).startsWith("book-");
        assertThat(created.slug().length()).isLessThanOrEqualTo(60);
        assertThat(created.sortOrder()).isEqualTo(10);
    }

    @Test
    @DisplayName("createBook rejects a duplicate name with 409 ADMIN_VOCAB_BOOK_EXISTS before writing")
    void rejectsDuplicateBookName() {
        when(repository.findAllBooks()).thenReturn(List.of(book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040)));

        assertThatThrownBy(() -> service.createBook(new AdminBookRequest(" 雅思核心词库 · 学术版 ", null, null, null, null, null), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_EXISTS);
                });
        verify(repository, never()).createBook(any());
        verify(auditLogRepository, never()).record(any());
    }

    @Test
    @DisplayName("createBook rejects a blank name with 400 VALIDATION_ERROR")
    void rejectsBlankBookName() {
        assertThatThrownBy(() -> service.createBook(new AdminBookRequest("   ", null, null, null, null, null), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(repository, never()).createBook(any());
    }

    @Test
    @DisplayName("createBook rejects an unsupported examType with 400 VALIDATION_ERROR")
    void rejectsUnknownExamType() {
        assertThatThrownBy(() -> service.createBook(
                new AdminBookRequest("雅思口语高频词", null, "SAT", null, null, null), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(repository, never()).createBook(any());
    }

    @Test
    @DisplayName("createBook defaults examType to IELTS when omitted")
    void defaultsExamTypeToIelts() {
        when(repository.findAllBooks()).thenReturn(List.of());
        when(repository.findMaxSortOrder()).thenReturn(Optional.empty());
        when(repository.bookSlugExists(any())).thenReturn(false);

        AdminBookDto created = service.createBook(
                new AdminBookRequest("雅思口语高频词", null, null, null, null, null), CLIENT_IP);

        assertThat(created.examType()).isEqualTo("IELTS");
    }

    @Test
    @DisplayName("updateBook keeps the stored examType when the patch omits or blanks it")
    void updateBookKeepsExamType() {
        VocabularyBookDetailRow current = book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040);
        when(repository.findBook(BOOK_A)).thenReturn(Optional.of(current));
        when(repository.findAllBooks()).thenReturn(List.of(current));

        AdminBookDto updated = service.updateBook(
                BOOK_A.toString(),
                new AdminBookRequest(null, null, " ", null, null, null),
                CLIENT_IP);

        assertThat(updated.examType()).isEqualTo(current.examType());
    }

    @Test
    @DisplayName("updateBook keeps omitted fields, clears nullable text on blank strings and audits")
    void updatesBookPartially() {
        VocabularyBookDetailRow current = book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040);
        when(repository.findBook(BOOK_A)).thenReturn(Optional.of(current));
        when(repository.findAllBooks()).thenReturn(List.of(current));

        AdminBookDto updated = service.updateBook(
                BOOK_A.toString(),
                new AdminBookRequest("  雅思核心词库 · 学术版 2027 ", "", "", " ", null, null),
                CLIENT_IP);

        ArgumentCaptor<VocabularyBookDetailRow> captor = ArgumentCaptor.forClass(VocabularyBookDetailRow.class);
        verify(repository).updateBook(captor.capture());
        VocabularyBookDetailRow stored = captor.getValue();
        assertThat(stored.name()).isEqualTo("雅思核心词库 · 学术版 2027");
        assertThat(stored.description()).isNull();
        assertThat(stored.level()).isNull();
        assertThat(stored.source()).isEqualTo("ECDICT 开源词典（MIT）");
        assertThat(stored.sortOrder()).isEqualTo(100);
        assertThat(stored.slug()).isEqualTo("ielts-ecdict-a1b2");
        assertThat(stored.builtIn()).isTrue();
        assertThat(updated.name()).isEqualTo("雅思核心词库 · 学术版 2027");
        assertThat(updated.wordCount()).isEqualTo(5040);

        ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AdminVocabularyService.ACTION_BOOK_UPDATE);
    }

    @Test
    @DisplayName("updateBook rejects renaming to another book's name")
    void rejectsRenameToExistingName() {
        VocabularyBookDetailRow current = book(BOOK_B, "book-1a2b", "雅思写作高频词", 140, false, 0);
        when(repository.findBook(BOOK_B)).thenReturn(Optional.of(current));
        when(repository.findAllBooks()).thenReturn(List.of(
                book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040), current));

        assertThatThrownBy(() -> service.updateBook(BOOK_B.toString(), new AdminBookRequest("雅思核心词库 · 学术版", null, null, null, null, null), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> assertThat(((AdminException) ex).code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_EXISTS));
        verify(repository, never()).updateBook(any());
    }

    @Test
    @DisplayName("deleteBook clears learners' selection, deletes the row and audits")
    void deletesBookAndClearsSelection() {
        when(repository.findBook(BOOK_B)).thenReturn(Optional.of(book(BOOK_B, "book-1a2b", "雅思写作高频词", 140, false, 0)));
        when(repository.countBooks()).thenReturn(2L);
        when(repository.deleteBook(BOOK_B)).thenReturn(1);

        AdminBookDeletedDto deleted = service.deleteBook(BOOK_B.toString(), CLIENT_IP);

        assertThat(deleted.bookId()).isEqualTo(BOOK_B.toString());
        verify(repository).clearBookSelection(BOOK_B);
        verify(repository).deleteBook(BOOK_B);
        ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(audit.capture());
        assertThat(audit.getValue().action()).isEqualTo(AdminVocabularyService.ACTION_BOOK_DELETE);
    }

    @Test
    @DisplayName("deleteBook refuses to remove the last remaining book with 409 ADMIN_VOCAB_BOOK_LAST")
    void refusesToDeleteLastBook() {
        when(repository.findBook(BOOK_A)).thenReturn(Optional.of(book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040)));
        when(repository.countBooks()).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteBook(BOOK_A.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_LAST);
                });
        verify(repository, never()).deleteBook(any());
        verify(repository, never()).clearBookSelection(any());
    }

    @Test
    @DisplayName("deleteBook reports 404 ADMIN_VOCAB_BOOK_NOT_FOUND for an unknown id")
    void deleteUnknownBookIs404() {
        when(repository.findBook(BOOK_B)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteBook(BOOK_B.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> assertThat(((AdminException) ex).code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_NOT_FOUND));
    }

    @Test
    @DisplayName("patchWord with bookIds replaces the word's books and returns the new membership")
    void patchWordReplacesBookMembership() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        VocabularyWordRow word = new VocabularyWordRow(WORD_ID, "benefit", null, "n.", "益处", null, null, null, null, "B1", created, created);
        when(repository.findWord(WORD_ID)).thenReturn(Optional.of(word));
        when(repository.findBook(BOOK_A)).thenReturn(Optional.of(book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040)));
        when(repository.findBook(BOOK_B)).thenReturn(Optional.of(book(BOOK_B, "book-1a2b", "雅思写作高频词", 140, false, 0)));
        when(vocabularyRepository.findTagNamesByWordIds(List.of(WORD_ID))).thenReturn(Map.of());
        when(repository.findBooksByWordIds(List.of(WORD_ID))).thenReturn(List.of(
                new VocabularyWordBookRow(WORD_ID, BOOK_B, "雅思写作高频词")));

        AdminVocabularyWordDto patched = service.patchWord(
                WORD_ID.toString(),
                new UpdateVocabularyWordRequest(null, null, null, null, null, null, null, null, null, null,
                        List.of(BOOK_B.toString(), BOOK_B.toString())),
                CLIENT_IP);

        verify(repository).replaceWordBooks(eq(WORD_ID), eq(List.of(BOOK_B)), any());
        assertThat(patched.books()).hasSize(1);
        assertThat(patched.books().get(0).bookId()).isEqualTo(BOOK_B.toString());
        assertThat(patched.books().get(0).name()).isEqualTo("雅思写作高频词");
    }

    @Test
    @DisplayName("patchWord rejects an unknown book id with 404 ADMIN_VOCAB_BOOK_NOT_FOUND")
    void patchWordRejectsUnknownBook() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        VocabularyWordRow word = new VocabularyWordRow(WORD_ID, "benefit", null, "n.", "益处", null, null, null, null, "B1", created, created);
        when(repository.findWord(WORD_ID)).thenReturn(Optional.of(word));
        when(repository.findBook(BOOK_B)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.patchWord(
                WORD_ID.toString(),
                new UpdateVocabularyWordRequest(null, null, null, null, null, null, null, null, null, null, List.of(BOOK_B.toString())),
                CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> assertThat(((AdminException) ex).code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_NOT_FOUND));
        verify(repository, never()).replaceWordBooks(any(), any(), any());
    }

    @Test
    @DisplayName("listWords passes the book filter through and returns each word's books")
    void listWordsFiltersByBookAndReturnsMembership() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        VocabularyWordRow word = new VocabularyWordRow(WORD_ID, "benefit", null, "n.", "益处", null, null, null, null, "B1", created, created);
        when(repository.findBook(BOOK_A)).thenReturn(Optional.of(book(BOOK_A, "ielts-ecdict-a1b2", "雅思核心词库 · 学术版", 100, true, 5040)));
        when(repository.countWords(null, null, BOOK_A)).thenReturn(1L);
        when(repository.findWords(null, null, BOOK_A, 20, 0)).thenReturn(List.of(word));
        when(vocabularyRepository.findTagNamesByWordIds(List.of(WORD_ID))).thenReturn(Map.of());
        when(repository.findBooksByWordIds(List.of(WORD_ID))).thenReturn(List.of(
                new VocabularyWordBookRow(WORD_ID, BOOK_A, "雅思核心词库 · 学术版")));

        AdminVocabularyListDataDto data = service.listWords(null, null, BOOK_A.toString(), 0, 20);

        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).books()).extracting("bookId").containsExactly(BOOK_A.toString());
        verify(repository).findWords(null, null, BOOK_A, 20, 0);
        verify(repository).countWords(null, null, BOOK_A);
    }

    @Test
    @DisplayName("listWords rejects an unknown book filter with 404 instead of an empty page")
    void listWordsRejectsUnknownBookFilter() {
        when(repository.findBook(BOOK_B)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listWords(null, null, BOOK_B.toString(), 0, 20))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> assertThat(((AdminException) ex).code()).isEqualTo(VocabularyErrorCodes.ADMIN_BOOK_NOT_FOUND));
        verify(repository, never()).countWords(any(), any(), any());
        verify(repository, never()).findWords(any(), any(), any(), anyInt(), anyLong());
    }

    private static VocabularyBookDetailRow book(
            UUID id, String slug, String name, int sortOrder, boolean builtIn, int wordCount) {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        return new VocabularyBookDetailRow(
                id, slug, name, "简介", "IELTS", "B2", "ECDICT 开源词典（MIT）", sortOrder, builtIn, wordCount, created, created);
    }

    private static void authenticateAdmin() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ADMIN_ID.toString())
                .claim("role", UserRole.ADMIN.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.ADMIN)))));
    }
}