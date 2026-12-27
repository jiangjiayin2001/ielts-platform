package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyMastery;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyCatalogItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyEntryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySelectionRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTagListDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 词书（word book）的业务入口：标签字典、词书目录、词书选择、学习计划、学习入口状态。
 *
 * <p>核心不变式：
 * <ul>
 *   <li>{@code vocab_settings} 有一行 = 学员「选择了」这本书；一本都没有就<b>不允许</b>开始学习，
 *       由 {@link #getEntry()} 返回 {@code NO_BOOK}，前端据此跳词书选择页；</li>
 *   <li>可以同时选多本；{@code active} 只决定统计与报表的默认口径，不限制学习范围；</li>
 *   <li>取消选择只删计划行，不删 {@code vocab_reviews} 学习流水，历史进度因此得以保留；</li>
 *   <li>换书不会把一本书的进度算到另一本头上——所有统计查询都按 {@code vocab_book_words} 过滤。</li>
 * </ul>
 *
 * <p>这套语义对齐 Anki 的「牌组 + 每牌组两道每日配额」模型：牌组必须先存在，
 * 新词与复习各自计数（见 {@code VocabularyMastery} 与 {@code VocabularyPlanRules}）。
 */
@Service
public class VocabularyCatalogService {

    private static final int MAX_TAG_NAME_LENGTH = 40;
    /** 学习入口状态。 */
    private static final String STATE_NO_BOOK = "NO_BOOK";
    private static final String STATE_BOOK_EMPTY = "BOOK_EMPTY";
    private static final String STATE_READY = "READY";
    private static final String STATE_ALL_DONE = "ALL_DONE";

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

    /** 词书选择页数据：全部可见词书 + 我的进度 + 我的计划 + 是否已选。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyCatalogItemDto.Data getCatalog(String rawExamType, String rawKeyword) {
        UUID userId = requireStudentId();
        return catalogOf(userId, rawExamType, rawKeyword);
    }

    /** 词汇模块入口：能不能直接开始学习，以及今天还能学多少。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyEntryDataDto getEntry() {
        UUID userId = requireStudentId();
        List<UUID> selected = repository.findSelectedBookIds(userId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ZoneId zone = zoneOf(userId);
        LocalDate today = LocalDate.ofInstant(now, zone);
        Instant dayStart = today.atStartOfDay(zone).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant();

        if (selected.isEmpty()) {
            return new VocabularyEntryDataDto(
                    STATE_NO_BOOK, List.of(), null, null, null, null,
                    new VocabularyEntryDataDto.Totals(0, 0, 0, 0));
        }

        VocabularySettingsRow plan = repository.findSettings(userId).orElseGet(() -> {
            VocabularySettingsRow first = repository.findUserSettings(userId).get(0);
            return first;
        });
        UUID activeId = repository.findEffectiveBookId(userId).orElse(selected.get(0));
        String activeName = nameOf(activeId);

        int totalWords = repository.countWordsInBooks(selected);
        int learned = repository.countLearnedInBooks(userId, selected);
        int mastered = repository.countMasteredInBooks(userId, selected);
        int due = repository.countDueReviewsInBooks(userId, selected, now);
        int mistakes = repository.countMistakeWordsInBooks(userId, selected);
        int availableNew = repository.countNewStudyWordsInBooks(userId, selected, plan.studyScope());

        int newDone = 0;
        int reviewDone = 0;
        for (UUID bookId : selected) {
            newDone += repository.countBookDayProgress(userId, bookId, "NEW", dayStart, dayEnd);
            reviewDone += repository.countBookDayProgress(userId, bookId, "REVIEW", dayStart, dayEnd);
        }
        int newRemaining = Math.max(0, Math.min(availableNew, plan.newPerDay() - newDone));
        int reviewRemaining = Math.max(0, Math.min(due, plan.reviewPerDay() - reviewDone));

        String state;
        if (totalWords == 0) {
            state = STATE_BOOK_EMPTY;
        } else if (newRemaining > 0 || reviewRemaining > 0 || mistakes > 0) {
            state = STATE_READY;
        } else {
            state = STATE_ALL_DONE;
        }

        return new VocabularyEntryDataDto(
                state,
                selected.stream().map(UUID::toString).toList(),
                activeId.toString(),
                activeName,
                new VocabularyEntryDataDto.PlanSummary(
                        plan.newPerDay(),
                        newDone,
                        plan.reviewPerDay(),
                        reviewDone,
                        plan.targetRetention(),
                        plan.listenEnabled(),
                        plan.spellingEnabled(),
                        plan.studyScope()),
                new VocabularyEntryDataDto.Available(
                        newRemaining, reviewRemaining, mistakes, 0),
                new VocabularyEntryDataDto.Totals(totalWords, learned, mastered, due));
    }

    /**
     * 提交词书选择（幂等覆盖）：提交的集合就是最终集合。
     *
     * <p>新增的书按默认计划写入；被取消的书删掉计划行但保留学习流水；{@code activeBookId}
     * 必须在集合内，否则回落到第一本。
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data selectBooks(VocabularySelectionRequest request) {
        UUID userId = requireStudentId();
        if (request == null || request.bookIds() == null) {
            throw VocabularyException.planInvalid("bookIds", "Must be a list of book ids.");
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Set<UUID> requested = new LinkedHashSet<>();
        for (String raw : request.bookIds()) {
            requested.add(requireBook(raw));
        }

        // 先取消不再需要的书（T72：软删除，只写 deselected_at，行与计划数字都保留），
        // 再补齐新书，避免中间态把 active 清空后没书可选。
        repository.deselectBooksExcept(userId, new ArrayList<>(requested), now);

        for (UUID bookId : requested) {
            VocabularySettingsRow current = repository.findBookSettings(userId, bookId).orElse(null);
            if (current != null) {
                continue;  // 本来就在学，计划原样保留
            }
            // 取消过的书回来时先尝试恢复历史计划（new_per_day 等数字不动），恢复不到才写默认值。
            if (repository.reactivateSettings(userId, bookId, now) > 0) {
                continue;
            }
            repository.upsertSettings(VocabularyPlanRules.defaultPlan(userId, bookId, now));
        }

        UUID active = parseOptional(request.activeBookId());
        if (active != null && !requested.contains(active)) {
            throw VocabularyException.planInvalid("activeBookId", "Must be one of bookIds.");
        }
        // 取消全部词书是合法操作（前端「全部取消」会提交空集合）：此时没有生效书，
        // 但不能在这里 iterator().next() 抛 NoSuchElementException 变成 500。
        // 上面 deselectBooksExcept(空集合) 已把所有计划行软删除（deselected_at 非空），历史学习记录仍保留。
        if (requested.isEmpty()) {
            return catalogOf(userId, null, null);
        }
        if (active == null) {
            active = repository.findActiveBookId(userId)
                    .filter(requested::contains)
                    .orElse(requested.iterator().next());
        }
        repository.activateBook(userId, active);
        return catalogOf(userId, null, null);
    }

    /** 兼容旧入口：把一本书加入学习（已选则保留原计划），并设为 active。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data addBook(
            String rawBookId, VocabularySettingsRequest request) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow existing = repository.findBookSettings(userId, bookId).orElse(null);
        if (existing == null && repository.reactivateSettings(userId, bookId, now) > 0) {
            // 曾取消过这本书：复用原计划数字，不回落默认值（T72）。
            existing = repository.findBookSettings(userId, bookId).orElse(null);
        }
        if (existing == null) {
            VocabularySettingsRow base = VocabularyPlanRules.defaultPlan(userId, bookId, now);
            repository.upsertSettings(
                    request == null ? base : VocabularyPlanRules.merge(userId, base, request));
        } else if (request != null) {
            repository.upsertSettings(VocabularyPlanRules.merge(userId, existing, request));
        }
        repository.activateBook(userId, bookId);
        return catalogOf(userId, null, null);
    }

    /** 切换 active 词书（不影响其它书的进度与计划）。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data activateBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        repository.activateBook(userId, bookId);
        return catalogOf(userId, null, null);
    }

    /** 修改一本书的学习计划（部分字段更新，未传字段沿用原值）。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularySettingsDto updateBookPlan(String rawBookId, VocabularySettingsRequest request) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        VocabularySettingsRow existing = repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        VocabularySettingsRow merged = VocabularyPlanRules.merge(userId, existing, request);
        repository.upsertSettings(merged);
        return new VocabularySettingsDto(
                bookId.toString(),
                merged.newPerDay(),
                merged.reviewPerDay(),
                merged.targetRetention(),
                merged.listenEnabled(),
                merged.spellingEnabled(),
                merged.studyScope());
    }

    /**
     * 取消选择一本书（T72 软删除：只写 deselected_at，计划数字与学习流水都保留）；
     * 若取消的是 active，则把剩下任意一本设为 active。
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data removeBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = requireBook(rawBookId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow removed = repository.findBookSettings(userId, bookId)
                .orElseThrow(VocabularyException::bookNotAdded);
        repository.removeBook(userId, bookId, now);
        if (removed.active()) {
            List<VocabularySettingsRow> remaining = repository.findUserSettings(userId);
            if (!remaining.isEmpty()) {
                repository.activateBook(userId, remaining.get(0).bookId());
            }
        }
        return catalogOf(userId, null, null);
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

    /**
     * 供自建词书服务（T71）在写操作后返回最新目录：与 {@code GET /vocabulary/books} 同口径，
     * 但在同一事务里读，能看到刚插入/刚删除的行。
     */
    public VocabularyCatalogItemDto.Data catalogFor(UUID userId) {
        return catalogOf(userId, null, null);
    }

    private VocabularyCatalogItemDto.Data catalogOf(
            UUID userId, String rawExamType, String rawKeyword) {
        String examType = trimToNull(rawExamType);
        String keyword = trimToNull(rawKeyword) == null
                ? null : trimToNull(rawKeyword).toLowerCase(java.util.Locale.ROOT);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        List<UUID> selected = repository.findSelectedBookIds(userId);
        Set<UUID> selectedSet = new HashSet<>(selected);
        UUID active = repository.findEffectiveBookId(userId).orElse(null);

        Map<UUID, VocabularySettingsRow> plans = new LinkedHashMap<>();
        for (VocabularySettingsRow row : repository.findUserSettings(userId)) {
            plans.put(row.bookId(), row);
        }

        List<VocabularyCatalogItemDto> items = new ArrayList<>();
        for (VocabularyBookStatRow row : repository.findBookStats(
                userId, now, VocabularyMastery.STABILITY_DAYS)) {
            if (examType != null && !examType.equalsIgnoreCase(row.examType())) {
                continue;
            }
            if (keyword != null
                    && (row.name() == null || !row.name().toLowerCase(java.util.Locale.ROOT).contains(keyword))) {
                continue;
            }
            VocabularySettingsRow plan = plans.get(row.bookId());
            int progress = row.totalWords() == 0
                    ? 0
                    : (int) Math.round(row.learned() * 100.0 / row.totalWords());
            items.add(new VocabularyCatalogItemDto(
                    row.bookId().toString(),
                    row.name(),
                    row.description(),
                    row.level(),
                    row.examType(),
                    row.builtIn(),
                    row.totalWords(),
                    row.learned(),
                    row.mastered(),
                    row.due(),
                    progress,
                    selectedSet.contains(row.bookId()),
                    row.bookId().equals(active),
                    plan == null ? null : plan.newPerDay(),
                    plan == null ? null : plan.reviewPerDay(),
                    plan == null ? null : plan.targetRetention(),
                    plan == null ? null : plan.listenEnabled(),
                    plan == null ? null : plan.spellingEnabled(),
                    plan == null ? null : plan.studyScope(),
                    !row.builtIn() && userId.equals(row.ownerUserId())));
        }
        String state = selected.isEmpty() ? STATE_NO_BOOK : STATE_READY;
        return new VocabularyCatalogItemDto.Data(
                items,
                active == null ? null : active.toString(),
                selected.stream().map(UUID::toString).toList(),
                state);
    }

    private String nameOf(UUID bookId) {
        for (var row : repository.findBooks()) {
            if (row.id().equals(bookId)) {
                return row.name();
            }
        }
        return null;
    }

    private UUID requireBook(String rawBookId) {
        UUID bookId = parseUuid(rawBookId);
        repository.findBookId(bookId).orElseThrow(VocabularyException::bookNotFound);
        return bookId;
    }

    private static UUID parseOptional(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return parseUuid(raw);
    }

    private static UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private ZoneId zoneOf(UUID userId) {
        String raw = repository.findUserTimezone(userId);
        if (raw == null || raw.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(raw.strip());
        } catch (RuntimeException ex) {
            return ZoneOffset.UTC;
        }
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 36) {
            throw AuthException.validation("bookId", "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("bookId", "Must be a valid UUID.");
        }
    }
}
