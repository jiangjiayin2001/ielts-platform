package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.ReviewResult;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyScheduler;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyNotebookItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyProgressDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyTodayDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Learner vocabulary slice (T33): today's study batch, spaced-repetition review and progress
 * statistics.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>the learner id always comes from the validated JWT ({@link CurrentUser}), never from the
 *       request body or query string;</li>
 *   <li>every read and write is scoped by {@code user_id}, so one learner can never observe or
 *       modify another learner's progress;</li>
 *   <li>the scheduler is a pure function ({@link VocabularyScheduler}) so the SRS rules are
 *       unit-tested independently of persistence and clock.</li>
 * </ul>
 */
@Service
public class VocabularyService {

    private static final int DEFAULT_TODAY_LIMIT = 20;
    private static final int MAX_TODAY_LIMIT = 100;
    private static final int DEFAULT_FAVORITE_LIMIT = 50;
    private static final int MAX_FAVORITE_LIMIT = 100;
    private static final int DEFAULT_NOTEBOOK_LIMIT = 100;
    private static final int MAX_NOTEBOOK_LIMIT = 200;
    private static final int MAX_FAVORITE_NOTE_LENGTH = 200;
    private static final int MAX_ID_LENGTH = 36;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final VocabularyRepository repository;

    public VocabularyService(VocabularyRepository repository) {
        this.repository = repository;
    }

    /**
     * Today's study batch: due review words first (ordered by next_review_at ascending), then new
     * words without progress (ordered by spelling) until {@code limit} cards are reached.
     *
     * <p>Limit strategy mirrors the practice history endpoint: absent or blank defaults to 20;
     * values above 100 are clamped to 100; non-numeric values and values below 1 fail with the
     * shared {@code VALIDATION_ERROR}.
     */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyTodayDataDto getToday(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeTodayLimit(rawLimit);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        List<VocabularyTodayRow> dueRows = repository.findDueWords(userId, now, limit);
        int remaining = limit - dueRows.size();
        List<VocabularyTodayRow> newRows = remaining > 0
                ? repository.findNewWords(userId, remaining)
                : List.of();

        List<VocabularyItemDto> items = new ArrayList<>(dueRows.size() + newRows.size());
        for (VocabularyTodayRow row : dueRows) {
            items.add(toItem(row, true));
        }
        for (VocabularyTodayRow row : newRows) {
            items.add(toItem(row, false));
        }
        return new VocabularyTodayDataDto(
                items,
                repository.countDue(userId, now),
                repository.countNew(userId),
                repository.countStarted(userId));
    }

    /**
     * Records one review result and advances the word's schedule. The first review of a word
     * creates its progress row; later reviews update the same row.
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyReviewDataDto reviewWord(String rawWordId, VocabularyReviewRequest request) {
        UUID userId = requireStudentId();
        UUID wordId = requireUuid(rawWordId, "wordId");
        ReviewResult result = requireResult(request == null ? null : request.result());
        VocabularyWordRow word = repository.findWord(wordId)
                .orElseThrow(VocabularyException::wordNotFound);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        VocabularyProgressRow existing = repository.findProgress(userId, word.id()).orElse(null);
        int currentStage = existing == null
                ? VocabularyScheduler.INITIAL_STAGE
                : existing.stage();
        int correctCount = existing == null ? 0 : existing.correctCount();
        int wrongCount = existing == null ? 0 : existing.wrongCount();
        if (result == ReviewResult.KNOWN) {
            correctCount++;
        } else {
            wrongCount++;
        }
        VocabularyScheduler.Schedule schedule = VocabularyScheduler.schedule(currentStage, result, now);
        VocabularyProgressRow row = new VocabularyProgressRow(
                existing == null ? UUID.randomUUID() : existing.id(),
                userId,
                word.id(),
                schedule.stage(),
                schedule.nextReviewAt(),
                correctCount,
                wrongCount,
                result.name(),
                existing == null ? now : existing.createdAt(),
                now);
        repository.upsertProgress(row);
        return new VocabularyReviewDataDto(
                word.id().toString(),
                row.stage(),
                formatUtc(row.nextReviewAt()),
                row.correctCount(),
                row.wrongCount());
    }

    /** Overall vocabulary statistics of the authenticated learner. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyProgressDataDto getProgress() {
        UUID userId = requireStudentId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        // "Today" is the UTC calendar day, matching how timestamps are stored.
        Instant startOfDay = LocalDate.ofInstant(now, ZoneOffset.UTC).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endOfDay = startOfDay.plus(1, ChronoUnit.DAYS);
        return new VocabularyProgressDataDto(
                repository.countTotalWords(),
                repository.countLearning(userId),
                repository.countMastered(userId),
                repository.countDue(userId, now),
                repository.countTodayReviewed(userId, startOfDay, endOfDay));
    }

    /**
     * Adds a word to the learner's favorites. The operation is idempotent: an already favorited
     * word returns the stored row unchanged (same id, note and createdAt).
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyFavoriteDto addFavorite(VocabularyFavoriteRequest request) {
        UUID userId = requireStudentId();
        UUID wordId = requireUuid(request == null ? null : request.wordId(), "wordId");
        String note = request == null ? null : request.note();
        if (note != null && note.length() > MAX_FAVORITE_NOTE_LENGTH) {
            throw AuthException.validation("note", "Must be at most 200 characters.");
        }
        repository.findWord(wordId).orElseThrow(VocabularyException::wordNotFound);
        VocabularyFavoriteRow existing = repository.findFavorite(userId, wordId).orElse(null);
        if (existing != null) {
            return toFavoriteDto(existing);
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularyFavoriteRow row = new VocabularyFavoriteRow(UUID.randomUUID(), userId, wordId, note, now);
        repository.insertFavoriteIfAbsent(row);
        VocabularyFavoriteRow stored = repository.findFavorite(userId, wordId).orElse(row);
        return toFavoriteDto(stored);
    }

    /** Removes one favorite; removing a word that is not favorited is a no-op (204). */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public void removeFavorite(String rawWordId) {
        UUID userId = requireStudentId();
        UUID wordId = requireUuid(rawWordId, "wordId");
        repository.deleteFavorite(userId, wordId);
    }

    /** Favorites of the authenticated learner, newest first. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyFavoriteListDataDto getFavorites(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeLimit(rawLimit, DEFAULT_FAVORITE_LIMIT, MAX_FAVORITE_LIMIT);
        List<VocabularyFavoriteItemDto> items = repository.findFavorites(userId, limit).stream()
                .map(VocabularyService::toFavoriteItemDto)
                .toList();
        return new VocabularyFavoriteListDataDto(items, repository.countFavorites(userId));
    }

    /** Merged notebook (favorites + words last marked FORGOT), most recent contact first. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyNotebookDataDto getNotebook(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeLimit(rawLimit, DEFAULT_NOTEBOOK_LIMIT, MAX_NOTEBOOK_LIMIT);
        List<VocabularyNotebookItemDto> items = repository.findNotebook(userId, limit).stream()
                .map(VocabularyService::toNotebookItemDto)
                .toList();
        return new VocabularyNotebookDataDto(items, repository.countNotebook(userId));
    }

    private static VocabularyItemDto toItem(VocabularyTodayRow row, boolean dueNow) {
        return new VocabularyItemDto(
                row.wordId().toString(),
                row.word(),
                row.phonetic(),
                row.partOfSpeech(),
                row.meaningCn(),
                row.meaningEn(),
                row.exampleSentence(),
                row.exampleTranslation(),
                row.tags(),
                row.level(),
                row.stage(),
                dueNow,
                row.favorited());
    }

    private static VocabularyFavoriteDto toFavoriteDto(VocabularyFavoriteRow row) {
        return new VocabularyFavoriteDto(
                row.id().toString(),
                row.wordId().toString(),
                row.note(),
                formatUtc(row.createdAt()));
    }

    private static VocabularyFavoriteItemDto toFavoriteItemDto(VocabularyFavoriteItemRow row) {
        return new VocabularyFavoriteItemDto(
                row.wordId().toString(),
                row.word(),
                row.phonetic(),
                row.meaningZh(),
                row.meaningEn(),
                row.note(),
                formatUtc(row.createdAt()));
    }

    private static VocabularyNotebookItemDto toNotebookItemDto(VocabularyNotebookRow row) {
        return new VocabularyNotebookItemDto(
                row.wordId().toString(),
                row.word(),
                row.phonetic(),
                row.meaningZh(),
                row.source(),
                row.stage(),
                formatUtc(row.lastReviewedAt()),
                masteryOf(row.state(), row.stability()));
    }

    /** Mastery bucket shared by the notebook and the library: NEW / LEARNING / MASTERED. */
    public static String masteryOf(String state, Double stability) {
        if (state == null || state.isBlank()) {
            return "NEW";
        }
        if ("REVIEW".equals(state) && stability != null && stability >= 21.0) {
            return "MASTERED";
        }
        return "LEARNING";
    }

    private static int normalizeLimit(String rawLimit, int defaultLimit, int maxLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return defaultLimit;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and " + maxLimit + ".");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, maxLimit);
    }

    private static int normalizeTodayLimit(String rawLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return DEFAULT_TODAY_LIMIT;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and 100.");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, MAX_TODAY_LIMIT);
    }

    private static ReviewResult requireResult(String raw) {
        if (raw != null) {
            String value = raw.strip();
            try {
                return ReviewResult.valueOf(value.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("result", "Must be KNOWN, UNSURE or FORGOT.");
    }

    private static UUID requireUuid(String raw, String field) {
        if (raw == null || raw.length() > MAX_ID_LENGTH) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            // Defense in depth: ADMIN tokens are rejected here even if the HTTP rule were relaxed.
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }
}
