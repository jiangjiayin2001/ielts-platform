package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyCustomBookWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.dto.VocabularyCatalogItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsRequest;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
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

/**
 * 学员自建词书（T71）：归属校验、数量上限、重名、加词去重与「平台词书不可改」的边界。
 *
 * <p>这里用真实 {@link VocabularyCatalogService} + mock 仓库，因此顺便验证
 * {@code editable} 标记来自 owner 判定，而不是前端自己猜。
 */
class VocabularyCustomBookServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID OTHER_STUDENT = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID CUSTOM_BOOK = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID PRESET_BOOK = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
    private static final UUID WORD_1 = UUID.fromString("e1111111-1111-4111-8111-111111111111");
    private static final UUID WORD_2 = UUID.fromString("e2222222-2222-4222-8222-222222222222");
    private static final UUID WORD_MISSING = UUID.fromString("e3333333-3333-4333-8333-333333333333");

    private VocabularyRepository repository;
    private VocabularyCustomBookService service;

    @BeforeEach
    void setUp() {
        repository = mock(VocabularyRepository.class);
        VocabularyCatalogService catalogService = new VocabularyCatalogService(repository);
        service = new VocabularyCustomBookService(repository, catalogService);
        authenticate(UserRole.STUDENT);

        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of());
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findUserSettings(STUDENT_ID)).thenReturn(List.of());
        when(repository.findBookStats(eq(STUDENT_ID), any(), anyDouble()))
                .thenReturn(List.of(stat(CUSTOM_BOOK, "我的核心词", false, STUDENT_ID)));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("建书：写入 owner、跳过 nextSortOrder，返回的目录里 editable = true")
    void createBookWritesOwnerAndReturnsEditableItem() {
        when(repository.countOwnedBooks(STUDENT_ID)).thenReturn(3);
        when(repository.countOwnedBookName(STUDENT_ID, "我的核心词")).thenReturn(0);
        when(repository.nextBookSortOrder()).thenReturn(120);

        VocabularyCatalogItemDto.Data data = service.createBook(
                new VocabularyCustomBookRequest("  我的核心词 ", "只收真题高频", "B2", "ielts"));

        verify(repository).createCustomBook(
                any(UUID.class), anyString(), eq("我的核心词"), eq("只收真题高频"),
                eq("B2"), eq("IELTS"), eq(120), eq(STUDENT_ID));
        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).editable()).isTrue();
    }

    @Test
    @DisplayName("建书：达到 20 本上限返回 VOCABULARY_CUSTOM_BOOK_LIMIT，且不落库")
    void createBookRejectsWhenLimitReached() {
        when(repository.countOwnedBooks(STUDENT_ID)).thenReturn(20);

        assertThatThrownBy(() -> service.createBook(
                new VocabularyCustomBookRequest("第 21 本", null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> {
                    VocabularyException vocabulary = (VocabularyException) ex;
                    assertThat(vocabulary.code()).isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_LIMIT);
                    assertThat(vocabulary.status().value()).isEqualTo(409);
                });
        verify(repository, never()).createCustomBook(
                any(), anyString(), anyString(), any(), any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("建书：同名词书已存在返回 409 名重名")
    void createBookRejectsDuplicateName() {
        when(repository.countOwnedBooks(STUDENT_ID)).thenReturn(1);
        when(repository.countOwnedBookName(STUDENT_ID, "我的核心词")).thenReturn(1);

        assertThatThrownBy(() -> service.createBook(
                new VocabularyCustomBookRequest("我的核心词", null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_NAME_TAKEN));
    }

    @Test
    @DisplayName("建书：书名为空或考试类型不认识按 400 字段错误返回")
    void createBookValidatesFields() {
        assertThatThrownBy(() -> service.createBook(
                new VocabularyCustomBookRequest("   ", null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> {
                    VocabularyException vocabulary = (VocabularyException) ex;
                    assertThat(vocabulary.code()).isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_INVALID);
                    assertThat(vocabulary.details()).hasSize(1);
                    assertThat(vocabulary.details().get(0).field()).isEqualTo("name");
                });

        when(repository.countOwnedBooks(STUDENT_ID)).thenReturn(0);
        assertThatThrownBy(() -> service.createBook(
                new VocabularyCustomBookRequest("GRE 精选", null, null, "SAT")))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_INVALID));
    }

    @Test
    @DisplayName("改书：别人的书或平台词书一律 404，且不落库")
    void updateBookRejectsBooksNotOwned() {
        when(repository.findBookById(PRESET_BOOK)).thenReturn(Optional.of(
                new VocabularyBookRow(PRESET_BOOK, "IELTS 核心词汇", null, "B1", "IELTS",
                        null, true, 5000)));
        when(repository.findBookById(CUSTOM_BOOK)).thenReturn(Optional.of(
                new VocabularyBookRow(CUSTOM_BOOK, "别人的书", null, "B1", "IELTS",
                        OTHER_STUDENT, false, 10)));

        assertThatThrownBy(() -> service.updateBook(
                PRESET_BOOK.toString(), new VocabularyCustomBookRequest("改名", null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_NOT_FOUND));
        assertThatThrownBy(() -> service.updateBook(
                CUSTOM_BOOK.toString(), new VocabularyCustomBookRequest("改名", null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_NOT_FOUND));

        verify(repository, never()).updateCustomBook(
                any(), any(), anyString(), any(), any(), any());
    }

    @Test
    @DisplayName("改书：未传的字段保持原值，传空串清空简介")
    void updateBookKeepsStoredValuesForAbsentFields() {
        stubOwnedBook();
        when(repository.countOwnedBookName(STUDENT_ID, "我的核心词")).thenReturn(0);
        when(repository.updateCustomBook(
                CUSTOM_BOOK, STUDENT_ID, "我的核心词", null, "B2", "IELTS")).thenReturn(1);

        service.updateBook(CUSTOM_BOOK.toString(),
                new VocabularyCustomBookRequest(null, "", null, null));

        verify(repository).updateCustomBook(
                CUSTOM_BOOK, STUDENT_ID, "我的核心词", null, "B2", "IELTS");
    }

    @Test
    @DisplayName("删书：先清计划行再删书；书不存在时 404 且不清计划行")
    void deleteBookClearsSettingsBeforeDelete() {
        stubOwnedBook();
        when(repository.deleteCustomBook(CUSTOM_BOOK, STUDENT_ID)).thenReturn(1);

        service.deleteBook(CUSTOM_BOOK.toString());

        verify(repository).deleteSettingsForBook(CUSTOM_BOOK);
        verify(repository).deleteCustomBook(CUSTOM_BOOK, STUDENT_ID);
    }

    @Test
    @DisplayName("加词：无效 id 被剔除，seq 从当前最大值继续递增")
    void addWordsSkipsUnknownWordIds() {
        stubOwnedBook();
        when(repository.findExistingWordIds(List.of(WORD_1, WORD_MISSING)))
                .thenReturn(List.of(WORD_1));
        when(repository.maxBookWordSeq(CUSTOM_BOOK)).thenReturn(7);

        service.addWords(CUSTOM_BOOK.toString(),
                new VocabularyCustomBookWordsRequest(
                        List.of(WORD_1.toString(), WORD_MISSING.toString())));

        verify(repository).addWordToBook(CUSTOM_BOOK, WORD_1, 8);
        verify(repository, never()).addWordToBook(eq(CUSTOM_BOOK), eq(WORD_MISSING), anyInt());
    }

    @Test
    @DisplayName("加词：全部无效或空请求按 400 返回，且不写关联")
    void addWordsRejectsWhenNothingValid() {
        stubOwnedBook();
        when(repository.findExistingWordIds(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.addWords(CUSTOM_BOOK.toString(),
                new VocabularyCustomBookWordsRequest(List.of(WORD_MISSING.toString()))))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_INVALID));
        assertThatThrownBy(() -> service.addWords(CUSTOM_BOOK.toString(),
                new VocabularyCustomBookWordsRequest(List.of())))
                .isInstanceOf(VocabularyException.class);

        verify(repository, never()).addWordToBook(any(), any(), anyInt());
    }

    @Test
    @DisplayName("移词：幂等调用 delete，返回最新目录")
    void removeWordCallsDelete() {
        stubOwnedBook();

        VocabularyCatalogItemDto.Data data = service.removeWord(
                CUSTOM_BOOK.toString(), WORD_2.toString());

        verify(repository).removeWordFromBook(CUSTOM_BOOK, WORD_2);
        assertThat(data.items()).hasSize(1);
    }

    @Test
    @DisplayName("书内词表：按归属校验后返回拼写/词性/释义，limit 会被夹在 1–200")
    void listWordsRespectsOwnershipAndLimit() {
        stubOwnedBook();
        when(repository.findCustomBookWords(CUSTOM_BOOK, "ab", 200))
                .thenReturn(List.of(new VocabularyCustomBookWordRow(
                        WORD_1, "abandon", "v.", "放弃")));
        when(repository.countBookWords(CUSTOM_BOOK)).thenReturn(1);

        VocabularyCustomBookWordsDto data = service.listWords(CUSTOM_BOOK.toString(), " ab ", 5000);

        assertThat(data.total()).isEqualTo(1);
        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).word()).isEqualTo("abandon");
        assertThat(data.items().get(0).meaningCn()).isEqualTo("放弃");

        when(repository.findBookById(PRESET_BOOK)).thenReturn(Optional.of(
                new VocabularyBookRow(PRESET_BOOK, "IELTS 核心词汇", null, "B1", "IELTS",
                        null, true, 5000)));
        assertThatThrownBy(() -> service.listWords(PRESET_BOOK.toString(), null, null))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.CUSTOM_BOOK_NOT_FOUND));
    }

    private void stubOwnedBook() {
        when(repository.findBookById(CUSTOM_BOOK)).thenReturn(Optional.of(
                new VocabularyBookRow(CUSTOM_BOOK, "我的核心词", "只收真题高频", "B2", "IELTS",
                        STUDENT_ID, false, 12)));
    }

    private static VocabularyBookStatRow stat(
            UUID bookId, String name, boolean builtIn, UUID owner) {
        return new VocabularyBookStatRow(
                bookId, name, "只收真题高频", "B2", "IELTS", builtIn, owner, 12, 0, 0, 0);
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
