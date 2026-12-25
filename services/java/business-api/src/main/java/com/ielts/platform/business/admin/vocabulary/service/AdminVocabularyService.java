package com.ielts.platform.business.admin.vocabulary.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminBookListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminTagRequest;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyDeletedDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyListDataDto;
import com.ielts.platform.business.admin.vocabulary.dto.AdminVocabularyWordDto;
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
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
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
            Integer rawPage,
            Integer rawPageSize
    ) {
        requireAdmin();
        int page = normalizePage(rawPage);
        int pageSize = normalizePageSize(rawPageSize);
        String keyword = normalizeKeyword(rawKeyword);
        String level = optionalLevel(rawLevel);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);

        long totalElements = repository.countWords(pattern, level);
        long offset = (long) page * pageSize;
        List<VocabularyWordRow> rows = totalElements == 0 || offset >= totalElements
                ? List.of()
                : repository.findWords(pattern, level, pageSize, offset);
        Map<UUID, List<String>> tagNames = vocabularyRepository.findTagNamesByWordIds(
                rows.stream().map(VocabularyWordRow::id).toList());
        List<AdminVocabularyWordDto> items = rows.stream()
                .map(row -> toDto(row, tagNames.getOrDefault(row.id(), List.of())))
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
        recordAudit(ACTION_WORD_CREATE, actorUserId, clientIp, "wordId=" + row.id());
        return toDto(row, tagNames);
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
        recordAudit(ACTION_WORD_UPDATE, actorUserId, clientIp, "wordId=" + wordId);
        return toDto(updated, tagNames);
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

    private static AdminVocabularyWordDto toDto(VocabularyWordRow row, List<String> tagNames) {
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
                tagNames);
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
    public AdminVocabularyDeletedDto deleteTag(String rawTagId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID tagId = requireUuid(rawTagId, "tagId");
        vocabularyRepository.findTag(tagId).orElseThrow(AdminVocabularyService::tagNotFound);
        if (vocabularyRepository.deleteTag(tagId) == 0) {
            throw tagNotFound();
        }
        recordAudit(ACTION_TAG_DELETE, actorUserId, clientIp, "tagId=" + tagId);
        return new AdminVocabularyDeletedDto(tagId.toString());
    }

    // --- 词书 ---

    @PreAuthorize("hasRole('ADMIN')")
    public AdminBookListDataDto listBooks() {
        requireAdmin();
        List<AdminBookDto> items = vocabularyRepository.findBooks().stream()
                .map(row -> new AdminBookDto(
                        row.id().toString(),
                        row.name(),
                        row.description(),
                        row.level(),
                        row.wordCount(),
                        null,
                        false))
                .toList();
        return new AdminBookListDataDto(items);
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
