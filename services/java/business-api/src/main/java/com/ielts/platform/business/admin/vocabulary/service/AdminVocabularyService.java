package com.ielts.platform.business.admin.vocabulary.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyWordDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminWordBookRefDto;
import com.ielts.platform.business.admin.vocabulary.dto.CreateVocabularyWordRequest;
import com.ielts.platform.business.admin.vocabulary.dto.ImportVocabularyRequest;
import com.ielts.platform.business.admin.vocabulary.dto.ImportVocabularyResultDto;
import com.ielts.platform.business.admin.vocabulary.dto.UpdateVocabularyWordRequest;
import com.ielts.platform.business.admin.vocabulary.repository.AdminVocabularyRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Administrator vocabulary management (T33): list, create, patch, delete and batch import.
 *
 * <p>Security invariants: every method requires {@code ROLE_ADMIN} both via HTTP rules and
 * {@code @PreAuthorize} + {@link CurrentUser#requireAdmin()}; every write records an audit row
 * inside the business transaction; duplicate spellings are reported as 409
 * {@code ADMIN_VOCAB_WORD_EXISTS} instead of a constraint violation leaking as 500.
 */
@Service
public class AdminVocabularyService {

    public static final String ACTION_WORD_CREATE = "ADMIN_VOCAB_CREATE";
    public static final String ACTION_WORD_UPDATE = "ADMIN_VOCAB_UPDATE";
    public static final String ACTION_WORD_DELETE = "ADMIN_VOCAB_DELETE";
    public static final String ACTION_WORD_IMPORT = "ADMIN_VOCAB_IMPORT";
    public static final String ACTION_TAG_CREATE = "ADMIN_VOCAB_TAG_CREATE";
    public static final String ACTION_TAG_UPDATE = "ADMIN_VOCAB_TAG_UPDATE";
    public static final String ACTION_TAG_DELETE = "ADMIN_VOCAB_TAG_DELETE";
    public static final String ACTION_BOOK_CREATE = "ADMIN_VOCAB_BOOK_CREATE";
    public static final String ACTION_BOOK_UPDATE = "ADMIN_VOCAB_BOOK_UPDATE";
    public static final String ACTION_BOOK_DELETE = "ADMIN_VOCAB_BOOK_DELETE";

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_WORD_LENGTH = 80;
    private static final int MAX_PHONETIC_LENGTH = 120;
    private static final int MAX_PART_OF_SPEECH_LENGTH = 32;
    private static final int MAX_MEANING_CN_LENGTH = 255;
    private static final int MAX_MEANING_EN_LENGTH = 255;
    private static final int MAX_EXAMPLE_LENGTH = 500;
    private static final int MAX_TAGS_LENGTH = 255;
    private static final int MAX_TAG_NAME_LENGTH = 40;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final int MAX_IMPORT_WORDS = 500;
    private static final int MAX_BOOK_NAME_LENGTH = 80;
    private static final int MAX_BOOK_DESCRIPTION_LENGTH = 300;
    private static final int MAX_BOOK_LEVEL_LENGTH = 24;
    private static final int MAX_BOOK_SOURCE_LENGTH = 200;
    private static final int MAX_BOOK_SORT_ORDER = 100_000;
    private static final int BOOK_SORT_ORDER_STEP = 10;
    private static final int MAX_BOOK_SLUG_LENGTH = 60;
    /** 词书适用考试，与 {@code V36} 的 vocab_books.exam_type 口径一致。 */
    private static final String DEFAULT_EXAM_TYPE = "IELTS";
    private static final List<String> EXAM_TYPES = List.of("IELTS", "TOEFL", "GRE", "CET4", "CET6");
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AdminVocabularyRepository repository;
    private final VocabularyRepository vocabularyRepository;
    private final AuditLogRepository auditLogRepository;

    public AdminVocabularyService(
            AdminVocabularyRepository repository,
            VocabularyRepository vocabularyRepository,
            AuditLogRepository auditLogRepository
    ) {
        this.repository = repository;
        this.vocabularyRepository = vocabularyRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public AdminVocabularyListDataDto listWords(
            String rawKeyword,
            String rawLevel,
            String rawBookId,
            Integer rawPage,
            Integer rawPageSize
    ) {
        requireAdmin();
        int page = normalizePage(rawPage);
        int pageSize = normalizePageSize(rawPageSize);
        String keyword = normalizeKeyword(rawKeyword);
        String level = optionalLevel(rawLevel);
        UUID bookId = optionalBookFilter(rawBookId);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);

        long totalElements = repository.countWords(pattern, level, bookId);
        long offset = (long) page * pageSize;
        List<VocabularyWordRow> rows = totalElements == 0 || offset >= totalElements
                ? List.of()
                : repository.findWords(pattern, level, bookId, pageSize, offset);
        Map<UUID, List<AdminWordBookRefDto>> books =
                booksByWordIds(rows.stream().map(VocabularyWordRow::id).toList());
        Map<UUID, List<String>> tagNames = vocabularyRepository.findTagNamesByWordIds(
                rows.stream().map(VocabularyWordRow::id).toList());
        List<AdminVocabularyWordDto> items = rows.stream()
                .map(row -> toDto(row,
                        tagNames.getOrDefault(row.id(), List.of()),
                        books.getOrDefault(row.id(), List.of())))
                .toList();
        return new AdminVocabularyListDataDto(
                items,
                new PageMetaDto(page, pageSize, totalElements, totalPages(totalElements, pageSize)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminVocabularyWordDto createWord(CreateVocabularyWordRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        PreparedWord prepared = prepareWord(request);
        if (repository.findWordByText(prepared.word()).isPresent()) {
            throw wordExists();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularyWordRow row = new VocabularyWordRow(
                UUID.randomUUID(),
                prepared.word(),
                prepared.phonetic(),
                prepared.partOfSpeech(),
                prepared.meaningCn(),
                prepared.meaningEn(),
                prepared.exampleSentence(),
                prepared.exampleTranslation(),
                prepared.tags(),
                prepared.level(),
                now,
                now);
        try {
            repository.createWord(row);
        } catch (DuplicateKeyException ex) {
            // Defensive translation: uk_vocab_words_word races must surface as 409, never 500.
            throw wordExists();
        }
        List<String> tagNames = applyTags(row.id(), request.tagNames());
        List<AdminWordBookRefDto> books = request.bookIds() == null
                ? List.of()
                : applyWordBooks(row.id(), request.bookIds());
        recordAudit(ACTION_WORD_CREATE, actorUserId, clientIp, "wordId=" + row.id());
        return toDto(row, tagNames, books);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminVocabularyWordDto patchWord(
            String rawWordId,
            UpdateVocabularyWordRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID wordId = requireUuid(rawWordId, "wordId");
        VocabularyWordRow current = repository.findWord(wordId)
                .orElseThrow(AdminVocabularyService::wordNotFound);
        String word = request != null && request.word() != null
                ? requireWord(request.word())
                : current.word();
        String phonetic = request != null && request.phonetic() != null
                ? optionalText(request.phonetic(), "phonetic", MAX_PHONETIC_LENGTH)
                : current.phonetic();
        String partOfSpeech = request != null && request.partOfSpeech() != null
                ? optionalText(request.partOfSpeech(), "partOfSpeech", MAX_PART_OF_SPEECH_LENGTH)
                : current.partOfSpeech();
        String meaningCn = request != null && request.meaningCn() != null
                ? requireMeaningCn(request.meaningCn())
                : current.meaningCn();
        String meaningEn = request != null && request.meaningEn() != null
                ? optionalText(request.meaningEn(), "meaningEn", MAX_MEANING_EN_LENGTH)
                : current.meaningEn();
        String exampleSentence = request != null && request.exampleSentence() != null
                ? optionalText(request.exampleSentence(), "exampleSentence", MAX_EXAMPLE_LENGTH)
                : current.exampleSentence();
        String exampleTranslation = request != null && request.exampleTranslation() != null
                ? optionalText(request.exampleTranslation(), "exampleTranslation", MAX_EXAMPLE_LENGTH)
                : current.exampleTranslation();
        String tags = request != null && request.tags() != null
                ? optionalText(request.tags(), "tags", MAX_TAGS_LENGTH)
                : current.tags();
        String level = request != null && request.level() != null
                ? optionalLevelValue(request.level())
                : current.level();

        if (!word.equalsIgnoreCase(current.word())) {
            repository.findWordByText(word).ifPresent(other -> {
                if (!other.id().equals(wordId)) {
                    throw wordExists();
                }
            });
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularyWordRow updated = new VocabularyWordRow(
                wordId,
                word,
                phonetic,
                partOfSpeech,
                meaningCn,
                meaningEn,
                exampleSentence,
                exampleTranslation,
                tags,
                level,
                current.createdAt(),
                now);
        try {
            repository.updateWord(updated);
        } catch (DuplicateKeyException ex) {
            throw wordExists();
        }
        List<String> tagNames = request != null && request.tagNames() != null
                ? applyTags(wordId, request.tagNames())
                : vocabularyRepository.findTagNamesByWordIds(List.of(wordId))
                        .getOrDefault(wordId, List.of());
        List<AdminWordBookRefDto> books = request != null && request.bookIds() != null
                ? applyWordBooks(wordId, request.bookIds())
                : booksByWordIds(List.of(wordId)).getOrDefault(wordId, List.of());
        recordAudit(ACTION_WORD_UPDATE, actorUserId, clientIp, "wordId=" + wordId);
        return toDto(updated, tagNames, books);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminVocabularyDeletedDto deleteWord(String rawWordId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID wordId = requireUuid(rawWordId, "wordId");
        repository.findWord(wordId).orElseThrow(AdminVocabularyService::wordNotFound);
        int deleted = repository.deleteWord(wordId);
        if (deleted == 0) {
            throw wordNotFound();
        }
        recordAudit(ACTION_WORD_DELETE, actorUserId, clientIp, "wordId=" + wordId);
        return new AdminVocabularyDeletedDto(wordId.toString());
    }

    /**
     * Batch import. Every entry is validated before anything is written; entries whose spelling
     * already exists (in the database or earlier in the same batch) are skipped and counted.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ImportVocabularyResultDto importWords(ImportVocabularyRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        List<CreateVocabularyWordRequest> rawWords = request == null ? null : request.words();
        if (rawWords == null || rawWords.isEmpty() || rawWords.size() > MAX_IMPORT_WORDS) {
            throw AuthException.validation("words", "Must contain between 1 and 500 words.");
        }
        List<PreparedWord> prepared = new ArrayList<>(rawWords.size());
        for (CreateVocabularyWordRequest raw : rawWords) {
            if (raw == null) {
                throw AuthException.validation("words", "Must not contain null.");
            }
            prepared.add(prepareWord(raw));
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Set<String> seen = new HashSet<>();
        int imported = 0;
        int skipped = 0;
        for (PreparedWord word : prepared) {
            String key = word.word().toLowerCase(Locale.ROOT);
            if (!seen.add(key) || repository.findWordByText(word.word()).isPresent()) {
                skipped++;
                continue;
            }
            VocabularyWordRow row = new VocabularyWordRow(
                    UUID.randomUUID(),
                    word.word(),
                    word.phonetic(),
                    word.partOfSpeech(),
                    word.meaningCn(),
                    word.meaningEn(),
                    word.exampleSentence(),
                    word.exampleTranslation(),
                    word.tags(),
                    word.level(),
                    now,
                    now);
            try {
                repository.createWord(row);
                imported++;
            } catch (DuplicateKeyException ex) {
                // Lost a spelling race against a concurrent write: count as skipped, not 500.
                skipped++;
            }
        }
        recordAudit(ACTION_WORD_IMPORT, actorUserId, clientIp,
                "imported=" + imported + ";skipped=" + skipped);
        return new ImportVocabularyResultDto(imported, skipped);
    }

    // --- helpers ---

    private static PreparedWord prepareWord(CreateVocabularyWordRequest request) {
        if (request == null) {
            throw AuthException.validation("word", "Must not be blank.");
        }
        return new PreparedWord(
                requireWord(request.word()),
                optionalText(request.phonetic(), "phonetic", MAX_PHONETIC_LENGTH),
                optionalText(request.partOfSpeech(), "partOfSpeech", MAX_PART_OF_SPEECH_LENGTH),
                requireMeaningCn(request.meaningCn()),
                optionalText(request.meaningEn(), "meaningEn", MAX_MEANING_EN_LENGTH),
                optionalText(request.exampleSentence(), "exampleSentence", MAX_EXAMPLE_LENGTH),
                optionalText(request.exampleTranslation(), "exampleTranslation", MAX_EXAMPLE_LENGTH),
                optionalText(request.tags(), "tags", MAX_TAGS_LENGTH),
                optionalLevelValue(request.level()));
    }

    private static AdminVocabularyWordDto toDto(
            VocabularyWordRow row, List<String> tagNames, List<AdminWordBookRefDto> books) {
        return new AdminVocabularyWordDto(
                row.id().toString(),
                row.word(),
                row.phonetic(),
                row.partOfSpeech(),
                row.meaningCn(),
                row.meaningEn(),
                row.exampleSentence(),
                row.exampleTranslation(),
                row.tags(),
                row.level(),
                formatUtc(row.createdAt()),
                formatUtc(row.updatedAt()),
                tagNames,
                books);
    }

    /** Groups (word → book) links by word, keeping the books' display order. */
    private Map<UUID, List<AdminWordBookRefDto>> booksByWordIds(List<UUID> wordIds) {
        Map<UUID, List<AdminWordBookRefDto>> result = new LinkedHashMap<>();
        for (VocabularyWordBookRow row : repository.findBooksByWordIds(wordIds)) {
            result.computeIfAbsent(row.wordId(), key -> new ArrayList<>())
                    .add(new AdminWordBookRefDto(row.bookId().toString(), row.name()));
        }
        return result;
    }

    /**
     * Replaces the word's book membership and returns the resulting books. Every id must name an
     * existing book; an empty list removes the word from every book.
     */
    private List<AdminWordBookRefDto> applyWordBooks(UUID wordId, List<String> rawBookIds) {
        List<UUID> bookIds = normalizeBookIds(rawBookIds);
        repository.replaceWordBooks(wordId, bookIds, Instant.now().truncatedTo(ChronoUnit.MILLIS));
        return booksByWordIds(List.of(wordId)).getOrDefault(wordId, List.of());
    }

    /** Validates and de-duplicates a client supplied book id list (order is preserved). */
    private List<UUID> normalizeBookIds(List<String> rawBookIds) {
        List<UUID> bookIds = new ArrayList<>();
        if (rawBookIds == null) {
            return bookIds;
        }
        for (String raw : rawBookIds) {
            UUID bookId = requireUuid(raw, "bookIds");
            if (repository.findBook(bookId).isEmpty()) {
                throw bookNotFound();
            }
            if (!bookIds.contains(bookId)) {
                bookIds.add(bookId);
            }
        }
        return bookIds;
    }

    /** Normalises administrator-entered tag names and replaces the word's tag links. */
    private List<String> applyTags(UUID wordId, List<String> rawTagNames) {
        List<String> names = new ArrayList<>();
        if (rawTagNames != null) {
            for (String raw : rawTagNames) {
                String name = raw == null ? null : raw.strip();
                if (name == null || name.isEmpty() || name.length() > MAX_TAG_NAME_LENGTH) {
                    throw AuthException.validation(
                            "tagNames", "标签名需要 1–40 个字符。");
                }
                if (!names.contains(name)) {
                    names.add(name);
                }
            }
        }
        vocabularyRepository.replaceWordTags(wordId, names);
        return names;
    }

    // --- 标签字典 ---

    @PreAuthorize("hasRole('ADMIN')")
    public AdminTagListDataDto listTags() {
        requireAdmin();
        return new AdminTagListDataDto(tagsOf());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminTagDto createTag(AdminTagRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        String name = requireTagName(request == null ? null : request.name());
        if (vocabularyRepository.findTagIdByName(name).isPresent()) {
            throw tagExists();
        }
        UUID tagId = UUID.randomUUID();
        try {
            vocabularyRepository.insertTag(tagId, name, vocabularyRepository.nextTagSortOrder());
        } catch (DuplicateKeyException ex) {
            throw tagExists();
        }
        recordAudit(ACTION_TAG_CREATE, actorUserId, clientIp, "tagId=" + tagId);
        return new AdminTagDto(tagId.toString(), name, 0, false);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminTagDto renameTag(String rawTagId, AdminTagRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID tagId = requireUuid(rawTagId, "tagId");
        String name = requireTagName(request == null ? null : request.name());
        VocabularyTagRow current = vocabularyRepository.findTag(tagId)
                .orElseThrow(AdminVocabularyService::tagNotFound);
        vocabularyRepository.findTagIdByName(name).ifPresent(other -> {
            if (!other.equals(tagId)) {
                throw tagExists();
            }
        });
        vocabularyRepository.updateTagName(tagId, name);
        recordAudit(ACTION_TAG_UPDATE, actorUserId, clientIp, "tagId=" + tagId);
        return new AdminTagDto(tagId.toString(), name, current.wordCount(), false);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminTagDeletedDto deleteTag(String rawTagId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID tagId = requireUuid(rawTagId, "tagId");
        vocabularyRepository.findTag(tagId).orElseThrow(AdminVocabularyService::tagNotFound);
        if (vocabularyRepository.deleteTag(tagId) == 0) {
            throw tagNotFound();
        }
        recordAudit(ACTION_TAG_DELETE, actorUserId, clientIp, "tagId=" + tagId);
        return new AdminTagDeletedDto(tagId.toString());
    }

    // --- 词书 ---

    @PreAuthorize("hasRole('ADMIN')")
    public AdminBookListDataDto listBooks() {
        requireAdmin();
        List<AdminBookDto> items = repository.findAllBooks().stream().map(AdminVocabularyService::toBookDto).toList();
        return new AdminBookListDataDto(items);
    }

    /**
     * Creates a book. {@code slug} is generated from the name (ASCII part) or from a random
     * suffix when the name has no ASCII letters, and is kept unique; sort order defaults to
     * "after the current last book".
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminBookDto createBook(AdminBookRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        if (request == null) {
            throw AuthException.validation("name", "词书名需要 1–80 个字符。");
        }
        String name = requireBookName(request.name());
        String description = optionalText(request.description(), "description", MAX_BOOK_DESCRIPTION_LENGTH);
        String examType = requireExamType(request.examType());
        String level = optionalText(request.level(), "level", MAX_BOOK_LEVEL_LENGTH);
        String source = optionalText(request.source(), "source", MAX_BOOK_SOURCE_LENGTH);
        int sortOrder = request.sortOrder() == null
                ? repository.findMaxSortOrder().map(max -> max + BOOK_SORT_ORDER_STEP).orElse(BOOK_SORT_ORDER_STEP)
                : requireBookSortOrder(request.sortOrder());
        ensureBookNameFree(name, null);
        UUID bookId = UUID.randomUUID();
        String slug = uniqueBookSlug(name, bookId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularyBookDetailRow row = new VocabularyBookDetailRow(
                bookId, slug, name, description, examType, level, source, sortOrder, false, 0, now, now);
        try {
            repository.createBook(row);
        } catch (DuplicateKeyException ex) {
            throw bookExists();
        }
        recordAudit(ACTION_BOOK_CREATE, actorUserId, clientIp, "bookId=" + bookId);
        return toBookDto(row);
    }

    /**
     * Updates a book. Absent (null) fields keep their stored value; blank strings clear the
     * nullable text columns; {@code sortOrder} stays when omitted.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminBookDto updateBook(String rawBookId, AdminBookRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID bookId = requireUuid(rawBookId, "bookId");
        VocabularyBookDetailRow current = repository.findBook(bookId)
                .orElseThrow(AdminVocabularyService::bookNotFound);
        if (request == null) {
            return toBookDto(current);
        }
        String name = request.name() != null ? requireBookName(request.name()) : current.name();
        String description = request.description() != null
                ? optionalText(request.description(), "description", MAX_BOOK_DESCRIPTION_LENGTH)
                : current.description();
        String examType = request.examType() != null && !request.examType().isBlank()
                ? requireExamType(request.examType())
                : current.examType();
        String level = request.level() != null
                ? optionalText(request.level(), "level", MAX_BOOK_LEVEL_LENGTH)
                : current.level();
        String source = request.source() != null
                ? optionalText(request.source(), "source", MAX_BOOK_SOURCE_LENGTH)
                : current.source();
        int sortOrder = request.sortOrder() != null
                ? requireBookSortOrder(request.sortOrder())
                : current.sortOrder();
        ensureBookNameFree(name, bookId);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularyBookDetailRow updated = new VocabularyBookDetailRow(
                bookId,
                current.slug(),
                name,
                description,
                examType,
                level,
                source,
                sortOrder,
                current.builtIn(),
                current.wordCount(),
                current.createdAt(),
                now);
        repository.updateBook(updated);
        recordAudit(ACTION_BOOK_UPDATE, actorUserId, clientIp, "bookId=" + bookId);
        return toBookDto(updated);
    }

    /**
     * Deletes a book. Its word links cascade with the row; learners who had picked it fall back
     * to the default book; the last remaining book cannot be deleted.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminBookDeletedDto deleteBook(String rawBookId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID bookId = requireUuid(rawBookId, "bookId");
        repository.findBook(bookId).orElseThrow(AdminVocabularyService::bookNotFound);
        if (repository.countBooks() <= 1) {
            throw AdminException.of(HttpStatus.CONFLICT,
                    VocabularyErrorCodes.ADMIN_BOOK_LAST,
                    VocabularyErrorCodes.MESSAGE_ADMIN_BOOK_LAST);
        }
        // 只清掉指向这本书的学习计划行；vocab_reviews / vocab_answer_logs 是学员历史，保留不动。
        repository.clearBookSelection(bookId);
        int deleted = repository.deleteBook(bookId);
        if (deleted == 0) {
            throw bookNotFound();
        }
        recordAudit(ACTION_BOOK_DELETE, actorUserId, clientIp, "bookId=" + bookId);
        return new AdminBookDeletedDto(bookId.toString());
    }

    private static AdminBookDto toBookDto(VocabularyBookDetailRow row) {
        return new AdminBookDto(
                row.id().toString(),
                row.slug(),
                row.name(),
                row.description(),
                row.examType(),
                row.level(),
                row.source(),
                row.sortOrder(),
                row.wordCount(),
                row.builtIn(),
                formatUtc(row.createdAt()),
                formatUtc(row.updatedAt()));
    }

    private void ensureBookNameFree(String name, UUID selfBookId) {
        if (repository.findAllBooks().stream()
                .anyMatch(book -> book.name().equalsIgnoreCase(name)
                        && (selfBookId == null || !book.id().equals(selfBookId)))) {
            throw bookExists();
        }
    }

    /** Builds a unique, URL-safe slug from the ASCII part of the name, falling back to the id. */
    private String uniqueBookSlug(String name, UUID bookId) {
        StringBuilder base = new StringBuilder();
        for (char ch : name.toLowerCase(Locale.ROOT).toCharArray()) {
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                base.append(ch);
            } else if (!base.isEmpty() && base.charAt(base.length() - 1) != '-') {
                base.append('-');
            }
        }
        String stem = base.toString().replaceAll("-+$", "");
        if (stem.isEmpty()) {
            stem = "book";
        }
        if (stem.length() > 40) {
            stem = stem.substring(0, 40).replaceAll("-+$", "");
        }
        String compactId = bookId.toString().replace("-", "");
        for (int attempt = 0; attempt < 5; attempt++) {
            String suffix = "-" + compactId.substring(attempt * 4, attempt * 4 + 4);
            String candidate = stem + suffix;
            if (candidate.length() > MAX_BOOK_SLUG_LENGTH) {
                candidate = candidate.substring(candidate.length() - MAX_BOOK_SLUG_LENGTH);
            }
            if (!repository.bookSlugExists(candidate)) {
                return candidate;
            }
        }
        return "book-" + compactId.substring(0, Math.min(12, compactId.length()));
    }

    private static String requireBookName(String raw) {
        String name = trimToNull(raw);
        if (name == null || name.length() > MAX_BOOK_NAME_LENGTH) {
            throw AuthException.validation("name", "词书名需要 1–80 个字符。");
        }
        return name;
    }

    private static int requireBookSortOrder(int sortOrder) {
        if (sortOrder < 0 || sortOrder > MAX_BOOK_SORT_ORDER) {
            throw AuthException.validation("sortOrder", "排序值需要在 0–100000 之间。");
        }
        return sortOrder;
    }

    /** 词书适用的考试类型：学员端按它筛选词书，建书时必填项缺省为 IELTS。 */
    private static String requireExamType(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return DEFAULT_EXAM_TYPE;
        }
        String upper = value.toUpperCase(java.util.Locale.ROOT);
        if (!EXAM_TYPES.contains(upper)) {
            throw AuthException.validation("examType",
                    "适用考试只能是 " + String.join(" / ", EXAM_TYPES) + "。");
        }
        return upper;
    }

    /** Parses the optional {@code bookId} query filter of the word list. */
    private UUID optionalBookFilter(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        UUID bookId = requireUuid(value, "bookId");
        if (repository.findBook(bookId).isEmpty()) {
            throw bookNotFound();
        }
        return bookId;
    }

    private static AdminException bookNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.ADMIN_BOOK_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_ADMIN_BOOK_NOT_FOUND);
    }

    private static AdminException bookExists() {
        return AdminException.of(HttpStatus.CONFLICT,
                VocabularyErrorCodes.ADMIN_BOOK_EXISTS,
                VocabularyErrorCodes.MESSAGE_ADMIN_BOOK_EXISTS);
    }

    private List<AdminTagDto> tagsOf() {
        List<AdminTagDto> items = new ArrayList<>();
        for (VocabularyTagRow row : vocabularyRepository.findTags()) {
            items.add(new AdminTagDto(row.id().toString(), row.name(), row.wordCount(), false));
        }
        return items;
    }

    private static String requireTagName(String raw) {
        String name = trimToNull(raw);
        if (name == null || name.length() > MAX_TAG_NAME_LENGTH) {
            throw AuthException.validation("name", "标签名需要 1–40 个字符。");
        }
        return name;
    }

    private static AdminException tagNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.ADMIN_TAG_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_ADMIN_TAG_NOT_FOUND);
    }

    private static AdminException tagExists() {
        return AdminException.of(HttpStatus.CONFLICT,
                VocabularyErrorCodes.ADMIN_TAG_EXISTS,
                VocabularyErrorCodes.MESSAGE_ADMIN_TAG_EXISTS);
    }

    private void recordAudit(String action, UUID actorUserId, String clientIp, String note) {
        String traceId = MDC.get("trace_id");
        auditLogRepository.record(new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                UserRole.ADMIN.name(),
                action,
                null,
                AuditEntry.RESULT_SUCCESS,
                clientIp,
                traceId == null || traceId.length() > MAX_TRACE_ID_LENGTH ? null : traceId,
                note,
                Instant.now()));
    }

    private static AdminException wordNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.ADMIN_WORD_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_ADMIN_WORD_NOT_FOUND);
    }

    private static AdminException wordExists() {
        return AdminException.of(HttpStatus.CONFLICT,
                VocabularyErrorCodes.ADMIN_WORD_EXISTS,
                VocabularyErrorCodes.MESSAGE_ADMIN_WORD_EXISTS);
    }

    private static int normalizePage(Integer rawPage) {
        if (rawPage == null) {
            return 0;
        }
        if (rawPage < 0) {
            throw AuthException.validation("page", "Must be at least 0.");
        }
        return rawPage;
    }

    private static int normalizePageSize(Integer rawPageSize) {
        if (rawPageSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawPageSize < 1) {
            throw AuthException.validation("pageSize", "Must be at least 1.");
        }
        return Math.min(rawPageSize, MAX_PAGE_SIZE);
    }

    private static int totalPages(long totalElements, int pageSize) {
        return totalElements == 0 ? 0 : (int) ((totalElements + pageSize - 1) / pageSize);
    }

    private static String normalizeKeyword(String raw) {
        String keyword = trimToNull(raw);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static String optionalLevel(String raw) {
        String value = trimToNull(raw);
        return value == null ? null : requireValidLevel(value);
    }

    /** Null/blank clears the nullable level column; any other value must be a known CEFR level. */
    private static String optionalLevelValue(String raw) {
        String value = trimToNull(raw);
        return value == null ? null : requireValidLevel(value);
    }

    private static String requireValidLevel(String value) {
        try {
            return AdminQuestionSetLevel.valueOf(value).name();
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("level", "Must be one of " + AdminQuestionSetLevel.allowedValues() + ".");
        }
    }

    private static String requireWord(String raw) {
        String word = trimToNull(raw);
        if (word == null) {
            throw AuthException.validation("word", "Must not be blank.");
        }
        if (word.length() > MAX_WORD_LENGTH) {
            throw AuthException.validation("word", "Must be at most 80 characters.");
        }
        return word;
    }

    private static String requireMeaningCn(String raw) {
        String meaning = trimToNull(raw);
        if (meaning == null) {
            throw AuthException.validation("meaningCn", "Must not be blank.");
        }
        if (meaning.length() > MAX_MEANING_CN_LENGTH) {
            throw AuthException.validation("meaningCn", "Must be at most 255 characters.");
        }
        return meaning;
    }

    private static String optionalText(String raw, String field, int maxLength) {
        String value = trimToNull(raw);
        if (value != null && value.length() > maxLength) {
            throw AuthException.validation(field, "Must be at most " + maxLength + " characters.");
        }
        return value;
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

    private static UUID requireAdmin() {
        UUID actorUserId = CurrentUser.requireUserId();
        CurrentUser.requireAdmin();
        return actorUserId;
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record PreparedWord(
            String word,
            String phonetic,
            String partOfSpeech,
            String meaningCn,
            String meaningEn,
            String exampleSentence,
            String exampleTranslation,
            String tags,
            String level
    ) {
    }
}
