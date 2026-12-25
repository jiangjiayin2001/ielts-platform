package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyBookDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyBookListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagListDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Learner-facing vocabulary catalogue: the tag dictionary and the word books (词书).
 *
 * <p>Tags and books are shared content; a learner adds books to their own study with a per-book
 * plan, and exactly one added book is the active one being studied.
 */
@Service
public class VocabularyCatalogService {

    private static final int MAX_TAG_NAME_LENGTH = 40;
    private static final int MIN_NEW_PER_DAY = 5;
    private static final int MAX_NEW_PER_DAY = 200;
    private static final double[] ALLOWED_RETENTIONS = {0.8, 0.85, 0.9, 0.95};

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

    /** All books plus which ones the learner added, the active book and each added plan. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyBookListDataDto getBooks() {
        UUID userId = requireStudentId();
        return booksOf(userId);
    }

    /** Adds a book with a study plan (daily new words + target retention) and makes it active. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyBookListDataDto addBook(String rawBookId, VocabularySettingsRequest request) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        Plan plan = requirePlan(request);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        repository.upsertSettings(new VocabularySettingsRow(
                userId,
                bookId,
                plan.newPerDay(),
                plan.targetRetention(),
                true,
                now,
                now));
        // 新加的这本设为当前，同时把其它词书的 active 清掉，保证每用户至多一本 active。
        repository.activateBook(userId, bookId);
        return booksOf(userId);
    }

    /** Switches the active book to another added book. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyBookListDataDto activateBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        repository.activateBook(userId, bookId);
        return booksOf(userId);
    }

    /** Updates the study plan of one added book. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyBookListDataDto updateBookPlan(
            String rawBookId, VocabularySettingsRequest request
    ) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        VocabularySettingsRow existing = repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        Plan plan = requirePlan(request);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        repository.upsertSettings(new VocabularySettingsRow(
                userId,
                bookId,
                plan.newPerDay(),
                plan.targetRetention(),
                existing.active(),
                existing.createdAt(),
                now));
        return booksOf(userId);
    }

    /** Removes a book from the learner's study; if it was active, another book takes over. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyBookListDataDto removeBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        VocabularySettingsRow removed = repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        repository.removeBook(userId, bookId);
        if (removed.active()) {
            // 移除的是当前词书：把剩下的第一本设成当前；一本都不剩时留空，读取时回落默认词书。
            List<VocabularySettingsRow> remaining = repository.findUserSettings(userId);
            if (!remaining.isEmpty()) {
                repository.activateBook(userId, remaining.get(0).bookId());
            }
        }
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
        List<VocabularyBookRow> rows = repository.findBooks();
        List<VocabularySettingsRow> plans = repository.findUserSettings(userId);
        Map<UUID, VocabularySettingsRow> byBook = new HashMap<>();
        for (VocabularySettingsRow plan : plans) {
            byBook.put(plan.bookId(), plan);
        }
        UUID active = repository.findActiveBookId(userId).orElse(null);
        List<VocabularyBookDto> items = new ArrayList<>(rows.size());
        for (VocabularyBookRow row : rows) {
            VocabularySettingsRow plan = byBook.get(row.id());
            items.add(new VocabularyBookDto(
                    row.id().toString(),
                    row.name(),
                    row.description(),
                    row.level(),
                    row.wordCount(),
                    plan != null,
                    row.id().equals(active),
                    plan == null ? null : plan.newPerDay(),
                    plan == null ? null : plan.targetRetention()));
        }
        return new VocabularyBookListDataDto(items, active == null ? null : active.toString());
    }

    private UUID requireBook(String rawBookId) {
        UUID bookId = parseUuid(rawBookId);
        repository.findBookId(bookId).orElseThrow(VocabularyException::bookNotFound);
        return bookId;
    }

    private static Plan requirePlan(VocabularySettingsRequest request) {
        if (request == null || request.newPerDay() == null) {
            throw AuthException.validation("newPerDay", "Must be between 5 and 200.");
        }
        int newPerDay = request.newPerDay();
        if (newPerDay < MIN_NEW_PER_DAY || newPerDay > MAX_NEW_PER_DAY) {
            throw AuthException.validation("newPerDay", "Must be between 5 and 200.");
        }
        Double retention = request.targetRetention();
        if (retention == null) {
            throw AuthException.validation(
                    "targetRetention", "Must be one of 0.8, 0.85, 0.9 or 0.95.");
        }
        boolean allowed = false;
        for (double candidate : ALLOWED_RETENTIONS) {
            if (Math.abs(candidate - retention) < 1e-9) {
                allowed = true;
                break;
            }
        }
        if (!allowed) {
            throw AuthException.validation(
                    "targetRetention", "Must be one of 0.8, 0.85, 0.9 or 0.95.");
        }
        return new Plan(newPerDay, retention);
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

    private record Plan(int newPerDay, double targetRetention) {
    }
}
