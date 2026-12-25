package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyBookListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 每本词书一份学习计划：加书、设为当前、改计划、移除的规则。 */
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
        when(repository.findBooks()).thenReturn(List.of(bookRow(BOOK_A, "A"), bookRow(BOOK_B, "B")));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("加书会写入该书的计划，并把它设为当前（清掉其它词的 active）")
    void addBookActivatesTheNewBook() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findUserSettings(STUDENT_ID))
                .thenReturn(List.of(settings(BOOK_A, 30, 0.9, true)));
        when(repository.findActiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_A));

        VocabularyBookListDataDto data = service.addBook(
                BOOK_A.toString(), new VocabularySettingsRequest(30, 0.9));

        verify(repository).upsertSettings(any(VocabularySettingsRow.class));
        verify(repository).activateBook(STUDENT_ID, BOOK_A);
        assertThat(data.activeBookId()).isEqualTo(BOOK_A.toString());
        assertThat(data.items().get(0).added()).isTrue();
        assertThat(data.items().get(0).active()).isTrue();
        assertThat(data.items().get(0).newPerDay()).isEqualTo(30);
    }

    @Test
    @DisplayName("移除当前词书后，把剩下的第一本词书设为当前")
    void removeActiveBookActivatesTheNext() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A))
                .thenReturn(Optional.of(settings(BOOK_A, 30, 0.9, true)));
        when(repository.findUserSettings(STUDENT_ID))
                .thenReturn(List.of(settings(BOOK_B, 10, 0.85, true)));
        when(repository.findActiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_B));

        service.removeBook(BOOK_A.toString());

        verify(repository).removeBook(STUDENT_ID, BOOK_A);
        verify(repository).activateBook(STUDENT_ID, BOOK_B);
    }

    @Test
    @DisplayName("对未加入的词书设当前会报错")
    void activateRequiresAddedBook() {
        when(repository.findBookId(BOOK_A)).thenReturn(Optional.of(BOOK_A));
        when(repository.findBookSettings(STUDENT_ID, BOOK_A)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.activateBook(BOOK_A.toString()))
                .isInstanceOf(VocabularyException.class);
        verify(repository, org.mockito.Mockito.never()).activateBook(eq(STUDENT_ID), any());
    }

    private static VocabularyBookRow bookRow(UUID id, String name) {
        return new VocabularyBookRow(id, name, "描述", "B1", 100);
    }

    private static VocabularySettingsRow settings(
            UUID bookId, int newPerDay, double retention, boolean active) {
        return new VocabularySettingsRow(
                STUDENT_ID,
                bookId,
                newPerDay,
                retention,
                active,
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
