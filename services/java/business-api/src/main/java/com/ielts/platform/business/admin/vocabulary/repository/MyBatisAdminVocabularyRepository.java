package com.ielts.platform.business.admin.vocabulary.repository;

import com.ielts.platform.business.admin.vocabulary.mapper.AdminVocabularyMapper;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link AdminVocabularyRepository}; SQL lives in
 * {@code mappers/admin/AdminVocabularyMapper.xml}.
 */
@Repository
public class MyBatisAdminVocabularyRepository implements AdminVocabularyRepository {

    private final AdminVocabularyMapper mapper;

    public MyBatisAdminVocabularyRepository(AdminVocabularyMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<VocabularyWordRow> findWords(
            String pattern, String level, UUID bookId, int limit, long offset) {
        return mapper.selectWords(pattern, level, bookId == null ? null : bookId.toString(), limit, offset);
    }

    @Override
    public long countWords(String pattern, String level, UUID bookId) {
        return mapper.countWords(pattern, level, bookId == null ? null : bookId.toString());
    }

    @Override
    public Optional<VocabularyWordRow> findWord(UUID wordId) {
        return Optional.ofNullable(mapper.selectWordById(wordId.toString()));
    }

    @Override
    public Optional<VocabularyWordRow> findWordByText(String word) {
        return Optional.ofNullable(mapper.selectWordByText(word));
    }

    @Override
    public void createWord(VocabularyWordRow word) {
        mapper.insertWord(
                word.id().toString(),
                word.word(),
                word.phonetic(),
                word.partOfSpeech(),
                word.meaningCn(),
                word.meaningEn(),
                word.exampleSentence(),
                word.exampleTranslation(),
                word.tags(),
                word.level(),
                word.createdAt(),
                word.updatedAt());
    }

    @Override
    public int updateWord(VocabularyWordRow word) {
        return mapper.updateWord(
                word.id().toString(),
                word.word(),
                word.phonetic(),
                word.partOfSpeech(),
                word.meaningCn(),
                word.meaningEn(),
                word.exampleSentence(),
                word.exampleTranslation(),
                word.tags(),
                word.level(),
                word.updatedAt());
    }

    @Override
    public int deleteWord(UUID wordId) {
        return mapper.deleteWord(wordId.toString());
    }

    // --- word ↔ book membership ---

    @Override
    public List<VocabularyWordBookRow> findBooksByWordIds(List<UUID> wordIds) {
        if (wordIds == null || wordIds.isEmpty()) {
            return List.of();
        }
        List<String> ids = wordIds.stream().distinct().map(UUID::toString).toList();
        return mapper.selectBooksByWordIds(ids);
    }

    @Override
    public List<UUID> findBookIdsByWordId(UUID wordId) {
        return mapper.selectBookIdsByWordId(wordId.toString()).stream().map(UUID::fromString).toList();
    }

    @Override
    @Transactional
    public void replaceWordBooks(UUID wordId, List<UUID> bookIds, Instant now) {
        if (bookIds == null || bookIds.isEmpty()) {
            mapper.deleteAllWordBooks(wordId.toString());
            return;
        }
        mapper.deleteWordBooksNotIn(
                wordId.toString(), bookIds.stream().distinct().map(UUID::toString).toList());
        Set<UUID> current = new HashSet<>(findBookIdsByWordId(wordId));
        for (UUID bookId : bookIds) {
            if (!current.contains(bookId)) {
                mapper.insertWordBook(bookId.toString(), wordId.toString(), now);
            }
        }
    }

    // --- word books ---

    @Override
    public List<VocabularyBookDetailRow> findAllBooks() {
        return mapper.selectBooks();
    }

    @Override
    public Optional<VocabularyBookDetailRow> findBook(UUID bookId) {
        return Optional.ofNullable(mapper.selectBookById(bookId.toString()));
    }

    @Override
    public boolean bookSlugExists(String slug) {
        return mapper.selectBookIdBySlug(slug) != null;
    }

    @Override
    public long countBooks() {
        return mapper.countBooks();
    }

    @Override
    public Optional<Integer> findMaxSortOrder() {
        return Optional.ofNullable(mapper.selectMaxSortOrder());
    }

    @Override
    public void createBook(VocabularyBookDetailRow book) {
        mapper.insertBook(
                book.id().toString(),
                book.slug(),
                book.name(),
                book.description(),
                book.examType(),
                book.level(),
                book.source(),
                book.sortOrder(),
                book.builtIn(),
                book.createdAt(),
                book.updatedAt());
    }

    @Override
    public int updateBook(VocabularyBookDetailRow book) {
        return mapper.updateBook(
                book.id().toString(),
                book.name(),
                book.description(),
                book.examType(),
                book.level(),
                book.source(),
                book.sortOrder(),
                book.updatedAt());
    }

    @Override
    public int clearBookSelection(UUID bookId) {
        return mapper.clearBookSelection(bookId.toString());
    }

    @Override
    public int deleteBook(UUID bookId) {
        return mapper.deleteBook(bookId.toString());
    }
}