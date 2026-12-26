package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.ReviewResult;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderSummaryRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMastery;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyScheduler;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopic;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteFolderDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteFolderRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFavoriteRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyFolderRequest;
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
import java.util.Arrays;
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
    private static final int MAX_FOLDER_NAME_LENGTH = 40;
    /** 生词本筛选里代表「未分类」的取值，与前端 chip 对应。 */
    private static final String UNFILED_SCOPE = "none";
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

    /** Notebook of favorited words only (most recently favorited first), filterable by folder. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyNotebookDataDto getNotebook(String rawLimit, String rawFolderId) {
        UUID userId = requireStudentId();
        int limit = normalizeLimit(rawLimit, DEFAULT_NOTEBOOK_LIMIT, MAX_NOTEBOOK_LIMIT);
        String scope = rawFolderId == null ? "" : rawFolderId.strip();
        UUID folderId = null;
        boolean unfiledOnly = false;
        if (!scope.isEmpty()) {
            if (UNFILED_SCOPE.equalsIgnoreCase(scope)) {
                unfiledOnly = true;
            } else {
                folderId = requireUuid(scope, "folderId");
                requireFolder(userId, folderId);
            }
        }
        List<VocabularyNotebookItemDto> items = repository
                .findNotebook(userId, limit, folderId, unfiledOnly).stream()
                .map(VocabularyService::toNotebookItemDto)
                .toList();
        return new VocabularyNotebookDataDto(items, repository.countNotebook(userId, folderId, unfiledOnly));
    }

    /** 学员的全部生词分类，附带每个分类下的词数。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyFolderListDataDto getFolders() {
        UUID userId = requireStudentId();
        List<VocabularyFolderDto> items = repository.findFolderSummaries(userId).stream()
                .map(VocabularyService::toFolderDto)
                .toList();
        return new VocabularyFolderListDataDto(items, items.size());
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyFolderDataDto createFolder(VocabularyFolderRequest request) {
        UUID userId = requireStudentId();
        String name = requireFolderName(request == null ? null : request.name());
        if (repository.folderNameExists(userId, name, null)) {
            throw VocabularyException.folderNameTaken();
        }
        VocabularyFolderRow row = new VocabularyFolderRow(
                UUID.randomUUID(),
                userId,
                name,
                repository.nextFolderSortOrder(userId),
                Instant.now().truncatedTo(ChronoUnit.MILLIS));
        repository.insertFolder(row);
        return new VocabularyFolderDataDto(toFolderDto(row, 0));
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyFolderDataDto renameFolder(String rawFolderId, VocabularyFolderRequest request) {
        UUID userId = requireStudentId();
        UUID folderId = requireUuid(rawFolderId, "folderId");
        requireFolder(userId, folderId);
        String name = requireFolderName(request == null ? null : request.name());
        if (repository.folderNameExists(userId, name, folderId)) {
            throw VocabularyException.folderNameTaken();
        }
        repository.updateFolderName(userId, folderId, name);
        int wordCount = repository.findFolderSummaries(userId).stream()
                .filter(summary -> summary.id().equals(folderId))
                .mapToInt(VocabularyFolderSummaryRow::wordCount)
                .findFirst()
                .orElse(0);
        return new VocabularyFolderDataDto(new VocabularyFolderDto(folderId.toString(), name, wordCount));
    }

    /**
     * 删除分类。收藏词不会被删掉，只是回到未分类（DB 外键 ON DELETE SET NULL 兜底）。
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public void deleteFolder(String rawFolderId) {
        UUID userId = requireStudentId();
        UUID folderId = requireUuid(rawFolderId, "folderId");
        requireFolder(userId, folderId);
        repository.deleteFolder(userId, folderId);
    }

    /**
     * 把某个收藏词放进分类（folderId 为 null 表示移回未分类）。词还没收藏时顺手收藏，
     * 前端「收藏并分类」只需要一个请求。
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyFavoriteFolderDataDto setFavoriteFolder(
            String rawWordId,
            VocabularyFavoriteFolderRequest request) {
        UUID userId = requireStudentId();
        UUID wordId = requireUuid(rawWordId, "wordId");
        String rawFolderId = request == null ? null : request.folderId();
        UUID folderId = rawFolderId == null || rawFolderId.isBlank()
                ? null
                : requireUuid(rawFolderId, "folderId");
        String folderName = null;
        if (folderId != null) {
            folderName = requireFolder(userId, folderId).name();
        }
        repository.findWord(wordId).orElseThrow(VocabularyException::wordNotFound);
        VocabularyFavoriteRow existing = repository.findFavorite(userId, wordId).orElse(null);
        if (existing == null) {
            repository.insertFavoriteIfAbsent(new VocabularyFavoriteRow(
                    UUID.randomUUID(),
                    userId,
                    wordId,
                    null,
                    Instant.now().truncatedTo(ChronoUnit.MILLIS)));
        }
        repository.updateFavoriteFolder(userId, wordId, folderId);
        return new VocabularyFavoriteFolderDataDto(
                wordId.toString(),
                folderId == null ? null : folderId.toString(),
                folderName);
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
                row.meaningEn(),
                row.collocation(),
                row.exampleSentence(),
                row.exampleTranslation(),
                row.partOfSpeech(),
                row.phoneticUk(),
                row.phoneticUs(),
                row.audioUkUrl(),
                row.audioUsUrl(),
                row.cefr(),
                row.topic(),
                VocabularyTopic.labelOf(row.topic()),
                splitTags(row.tags()),
                row.source(),
                row.stage(),
                formatUtc(row.lastReviewedAt()),
                formatUtc(row.favoritedAt()),
                masteryOf(row.state(), row.stability()),
                row.folderId() == null ? null : row.folderId().toString(),
                row.folderName());
    }

    /** 词条标签在库里是逗号分隔的字符串；空值返回空列表，不返回 null，前端可以无条件遍历。 */
    private static List<String> splitTags(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .toList();
    }

    private static VocabularyFolderDto toFolderDto(VocabularyFolderSummaryRow row) {
        return new VocabularyFolderDto(row.id().toString(), row.name(), row.wordCount());
    }

    private static VocabularyFolderDto toFolderDto(VocabularyFolderRow row, int wordCount) {
        return new VocabularyFolderDto(row.id().toString(), row.name(), wordCount);
    }

    /** 分类名校验：先裁剪首尾空格，再看长度，避免多敲一个空格被判为非法。 */
    private static String requireFolderName(String rawName) {
        String name = rawName == null ? "" : rawName.strip();
        if (name.isEmpty() || name.length() > MAX_FOLDER_NAME_LENGTH) {
            throw VocabularyException.folderNameInvalid();
        }
        return name;
    }

    private VocabularyFolderRow requireFolder(UUID userId, UUID folderId) {
        return repository.findFolder(userId, folderId).orElseThrow(VocabularyException::folderNotFound);
    }

    /** Mastery bucket shared by the notebook and the library: NEW / LEARNING / MASTERED. */
    public static String masteryOf(String state, Double stability) {
        if (state == null || state.isBlank()) {
            return "NEW";
        }
        if (VocabularyMastery.isMastered(state, stability)) {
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
