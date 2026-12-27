package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyCustomBookWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.dto.VocabularyCatalogItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyCustomBookWordsRequest;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 学员自建词书（T71）：从平台词库里挑词，组装成自己的词书。
 *
 * <p>不变式：
 * <ul>
 *   <li>自建书 = {@code vocab_books.owner_user_id = 自己} 且 {@code built_in = 0}；
 *       平台词书（{@code built_in = 1}）与管理端建的书（owner 为 NULL、built_in = 0）
 *       都不能被学员改写，写操作统一按 {@code owner + built_in = 0} 过滤，0 行受影响即 404；</li>
 *   <li>每位学员最多 {@value #MAX_CUSTOM_BOOKS} 本；同一学员书名唯一（应用层先查 + V37 唯一键兜底）；</li>
 *   <li>自建书只是 {@code vocab_book_words} 里的一组引用，<b>不复制</b> {@code vocab_words} 数据；
 *       因此删书只删关联行（外键级联），不会影响平台词库；</li>
 *   <li>删书前先删 {@code vocab_settings} 里这本书的计划行（该表 {@code book_id} 无外键），
 *       否则入口状态会误判成「还选着一本不存在的书」；{@code vocab_reviews} 学习流水一律保留。</li>
 * </ul>
 *
 * <p>所有写操作都返回最新的词书目录（与 {@code GET /vocabulary/books} 同口径），
 * 前端一次请求即可刷新整页，不需要再补一次读取。
 */
@Service
public class VocabularyCustomBookService {

    /** 每位学员自建词书数量上限。 */
    static final int MAX_CUSTOM_BOOKS = 20;
    static final int MAX_NAME_LENGTH = 40;
    static final int MAX_DESCRIPTION_LENGTH = 200;
    static final int MAX_LEVEL_LENGTH = 24;
    /** 一次加词请求的单词上限。 */
    static final int MAX_WORDS_PER_REQUEST = 200;

    private static final String DEFAULT_EXAM_TYPE = "IELTS";
    /** 与 {@code V36} 的 vocab_books.exam_type 口径一致。 */
    private static final List<String> EXAM_TYPES = List.of("IELTS", "TOEFL", "GRE", "CET4", "CET6");
    private static final int SLUG_RANDOM_LENGTH = 8;
    private static final int SLUG_ASCII_MAX = 32;

    private final VocabularyRepository repository;
    private final VocabularyCatalogService catalogService;

    public VocabularyCustomBookService(
            VocabularyRepository repository,
            VocabularyCatalogService catalogService) {
        this.repository = repository;
        this.catalogService = catalogService;
    }

    /** 建一本空词书；建完立刻出现在目录里（未选中状态）。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data createBook(VocabularyCustomBookRequest request) {
        UUID userId = requireStudentId();
        String name = requireName(request == null ? null : request.name());
        String description = optionalText(
                request == null ? null : request.description(), "description", MAX_DESCRIPTION_LENGTH);
        String level = optionalText(request == null ? null : request.level(), "level", MAX_LEVEL_LENGTH);
        String examType = request == null || request.examType() == null || request.examType().isBlank()
                ? DEFAULT_EXAM_TYPE
                : requireExamType(request.examType());

        if (repository.countOwnedBooks(userId) >= MAX_CUSTOM_BOOKS) {
            throw VocabularyException.customBookLimit();
        }
        if (repository.countOwnedBookName(userId, name) > 0) {
            throw VocabularyException.customBookNameTaken();
        }

        UUID bookId = UUID.randomUUID();
        try {
            repository.createCustomBook(
                    bookId, slugOf(name, bookId), name, description, level, examType,
                    repository.nextBookSortOrder(), userId);
        } catch (DuplicateKeyException ex) {
            // 极少数并发/ slug 碰撞：唯一键是我们最后一道防线，按重名处理更符合用户预期。
            throw VocabularyException.customBookNameTaken();
        }
        return catalogService.catalogFor(userId);
    }

    /** 改书名/简介/难度/考试类型；字段传 null 表示不改，空串表示清空可空字段。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data updateBook(String rawBookId, VocabularyCustomBookRequest request) {
        UUID userId = requireStudentId();
        UUID bookId = requireUuid(rawBookId, "bookId");
        VocabularyBookRow current = requireOwnedBook(bookId, userId);
        if (request == null) {
            return catalogService.catalogFor(userId);
        }
        String name = request.name() == null ? current.name() : requireName(request.name());
        String description = request.description() == null
                ? current.description()
                : optionalText(request.description(), "description", MAX_DESCRIPTION_LENGTH);
        String level = request.level() == null
                ? current.level()
                : optionalText(request.level(), "level", MAX_LEVEL_LENGTH);
        String examType = request.examType() == null || request.examType().isBlank()
                ? current.examType()
                : requireExamType(request.examType());

        if (!name.equals(current.name()) && repository.countOwnedBookName(userId, name) > 0) {
            throw VocabularyException.customBookNameTaken();
        }
        try {
            int updated = repository.updateCustomBook(bookId, userId, name, description, level, examType);
            if (updated == 0) {
                throw VocabularyException.customBookNotFound();
            }
        } catch (DuplicateKeyException ex) {
            throw VocabularyException.customBookNameTaken();
        }
        return catalogService.catalogFor(userId);
    }

    /** 删一本自建书：先清相关计划行，再删书（书词关联由外键级联删除）。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data deleteBook(String rawBookId) {
        UUID userId = requireStudentId();
        UUID bookId = requireUuid(rawBookId, "bookId");
        requireOwnedBook(bookId, userId);
        repository.deleteSettingsForBook(bookId);
        int deleted = repository.deleteCustomBook(bookId, userId);
        if (deleted == 0) {
            throw VocabularyException.customBookNotFound();
        }
        return catalogService.catalogFor(userId);
    }

    /** 往自建书里批量加词；无效 id 静默剔除，重复词忽略。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data addWords(String rawBookId, VocabularyCustomBookWordsRequest request) {
        UUID userId = requireStudentId();
        UUID bookId = requireUuid(rawBookId, "bookId");
        requireOwnedBook(bookId, userId);
        List<UUID> wordIds = parseWordIds(request);
        List<UUID> existing = repository.findExistingWordIds(wordIds);
        if (existing.isEmpty()) {
            throw VocabularyException.customBookInvalid("wordIds", "请选择至少一个词库里真实存在的单词。");
        }
        int seq = repository.maxBookWordSeq(bookId);
        for (UUID wordId : existing) {
            seq += 1;
            repository.addWordToBook(bookId, wordId, seq);
        }
        return catalogService.catalogFor(userId);
    }

    /** 从自建书里移出一个词；不在书里也按成功处理（幂等）。 */    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyCatalogItemDto.Data removeWord(String rawBookId, String rawWordId) {
        UUID userId = requireStudentId();
        UUID bookId = requireUuid(rawBookId, "bookId");
        UUID wordId = requireUuid(rawWordId, "wordId");
        requireOwnedBook(bookId, userId);
        repository.removeWordFromBook(bookId, wordId);
        return catalogService.catalogFor(userId);
    }

    /** 书内单词列表（按加入顺序，可按拼写过滤），供「我的词书」抽屉展示与移词。 */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional(readOnly = true)
    public VocabularyCustomBookWordsDto listWords(String rawBookId, String keyword, Integer limit) {
        UUID userId = requireStudentId();
        UUID bookId = requireUuid(rawBookId, "bookId");
        requireOwnedBook(bookId, userId);
        int effectiveLimit = limit == null
                ? VocabularyCustomBookWordsDto.MAX_LIMIT
                : Math.max(1, Math.min(limit, VocabularyCustomBookWordsDto.MAX_LIMIT));
        String needle = keyword == null || keyword.isBlank() ? null : keyword.trim();
        List<VocabularyCustomBookWordsDto.Item> items = new ArrayList<>();
        for (VocabularyCustomBookWordRow row
                : repository.findCustomBookWords(bookId, needle, effectiveLimit)) {
            items.add(new VocabularyCustomBookWordsDto.Item(
                    row.wordId().toString(), row.word(), row.partOfSpeech(), row.meaningCn()));
        }
        return new VocabularyCustomBookWordsDto(items, repository.countBookWords(bookId));
    }

    private VocabularyBookRow requireOwnedBook(UUID bookId, UUID userId) {        VocabularyBookRow row = repository.findBookById(bookId)
                .orElseThrow(VocabularyException::customBookNotFound);
        if (row.builtIn() || !userId.equals(row.ownerUserId())) {
            throw VocabularyException.customBookNotFound();
        }
        return row;
    }

    private static List<UUID> parseWordIds(VocabularyCustomBookWordsRequest request) {
        if (request == null || request.wordIds() == null || request.wordIds().isEmpty()) {
            throw VocabularyException.customBookInvalid("wordIds", "请先选择要加入词书的单词。");
        }
        Set<UUID> ids = new LinkedHashSet<>();
        for (String raw : request.wordIds()) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            ids.add(requireUuid(raw, "wordIds"));
        }
        if (ids.isEmpty()) {
            throw VocabularyException.customBookInvalid("wordIds", "请先选择要加入词书的单词。");
        }
        if (ids.size() > MAX_WORDS_PER_REQUEST) {
            throw VocabularyException.customBookInvalid(
                    "wordIds", "一次最多加入 " + MAX_WORDS_PER_REQUEST + " 个单词。");
        }
        return new ArrayList<>(ids);
    }

    private static String requireName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) {
            throw VocabularyException.customBookInvalid(
                    "name", "词书名需要 1–" + MAX_NAME_LENGTH + " 个字符。");
        }
        return name;
    }

    private static String optionalText(String raw, String field, int maxLength) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.codePointCount(0, value.length()) > maxLength) {
            throw VocabularyException.customBookInvalid(
                    field, "长度不能超过 " + maxLength + " 个字符。");
        }
        return value;
    }

    private static String requireExamType(String raw) {
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!EXAM_TYPES.contains(value)) {
            throw VocabularyException.customBookInvalid(
                    "examType", "考试类型需要是 " + String.join(" / ", EXAM_TYPES) + " 之一。");
        }
        return value;
    }

    /** slug 只做唯一标识用：取书名里的 ASCII 字母数字，取不到就用固定前缀 + 随机后缀。 */
    private static String slugOf(String name, UUID bookId) {
        StringBuilder slug = new StringBuilder();
        for (int i = 0; i < name.length() && slug.length() < SLUG_ASCII_MAX; i++) {
            char ch = name.charAt(i);
            if (ch < 128 && Character.isLetterOrDigit(ch)) {
                slug.append(Character.toLowerCase(ch));
            } else if (slug.length() > 0 && slug.charAt(slug.length() - 1) != '-') {
                slug.append('-');
            }
        }
        String base = slug.toString().replaceAll("-+$", "");
        if (base.isEmpty()) {
            base = "custom-book";
        }
        return base + "-" + bookId.toString().substring(0, SLUG_RANDOM_LENGTH);
    }

    private static UUID requireUuid(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw VocabularyException.customBookInvalid(field, "标识不能为空。");
        }
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException ex) {
            throw VocabularyException.customBookInvalid(field, "标识格式不正确。");
        }
    }

    private static UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }
}
