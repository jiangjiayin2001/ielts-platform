package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyBookDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyBookListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagListDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Learner-facing vocabulary catalogue: the tag dictionary and the word books (词书).
 *
 * <p>Tags and books are shared content; only the book selection is per learner and always taken
 * from the validated token.
 */
@Service
public class VocabularyCatalogService {

    private static final int MAX_TAG_NAME_LENGTH = 40;

    private final VocabularyRepository repository;

    public VocabularyCatalogService(VocabularyRepository repository) {
        this.repository = repository;
    }

    /** Tag dictionary, ordered by the administrator-defined sort order. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyTagListDataDto getTags() {
        requireStudentId();
        List<VocabularyTagDto> items = new ArrayList<>();
        for (VocabularyTagRow row : repository.findTags()) {
            items.add(new VocabularyTagDto(row.id().toString(), row.name(), row.wordCount()));
        }
        return new VocabularyTagListDataDto(items);
    }

    /** All books plus which one is currently selected (defaults to the first book). */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyBookListDataDto getBooks() {
        UUID userId = requireStudentId();
        return booksOf(userId);
    }

    /** Switches the learner to another book; returns the refreshed list. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyBookListDataDto selectBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = parseUuid(rawBookId);
        repository.findBookId(bookId).orElseThrow(VocabularyException::bookNotFound);
        repository.updateSelectedBook(userId, bookId);
        return booksOf(userId);
    }

    /** Validates a free-text tag name coming from an administrator form. */
    static String requireTagName(String raw) {
        String name = raw == null ? null : raw.strip();
        if (name == null || name.isEmpty()) {
            throw AuthException.validation("name", "标签名不能为空。");
        }
        if (name.length() > MAX_TAG_NAME_LENGTH) {
            throw AuthException.validation("name", "标签名最多 40 个字符。");
        }
        return name;
    }

    private VocabularyBookListDataDto booksOf(UUID userId) {
        UUID selected = repository.findEffectiveBookId(userId).orElse(null);
        List<VocabularyBookRow> rows = repository.findBooks();
        List<VocabularyBookDto> items = new ArrayList<>(rows.size());
        for (VocabularyBookRow row : rows) {
            items.add(new VocabularyBookDto(
                    row.id().toString(),
                    row.name(),
                    row.description(),
                    row.level(),
                    row.wordCount(),
                    row.id().equals(selected)));
        }
        return new VocabularyBookListDataDto(items, selected == null ? null : selected.toString());
    }

    private static UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.length() > 36) {
            throw AuthException.validation("bookId", "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("bookId", "Must be a valid UUID.");
        }
    }
}
