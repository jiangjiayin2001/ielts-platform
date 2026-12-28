package com.ielts.platform.business.admin.vocabulary.mapper;

import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator vocabulary management (ADR 0007: no MyBatis-Plus).
 * All SQL lives in {@code classpath:mappers/admin/AdminVocabularyMapper.xml}.
 */
@Mapper
public interface AdminVocabularyMapper {

    List<VocabularyWordRow> selectWords(
            @Param("pattern") String pattern,
            @Param("level") String level,
            @Param("bookId") String bookId,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    long countWords(
            @Param("pattern") String pattern,
            @Param("level") String level,
            @Param("bookId") String bookId
    );

    VocabularyWordRow selectWordById(@Param("id") String id);

    VocabularyWordRow selectWordByText(@Param("word") String word);

    int insertWord(
            @Param("id") String id,
            @Param("word") String word,
            @Param("phonetic") String phonetic,
            @Param("partOfSpeech") String partOfSpeech,
            @Param("meaningCn") String meaningCn,
            @Param("meaningEn") String meaningEn,
            @Param("exampleSentence") String exampleSentence,
            @Param("exampleTranslation") String exampleTranslation,
            @Param("tags") String tags,
            @Param("level") String level,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    int updateWord(
            @Param("id") String id,
            @Param("word") String word,
            @Param("phonetic") String phonetic,
            @Param("partOfSpeech") String partOfSpeech,
            @Param("meaningCn") String meaningCn,
            @Param("meaningEn") String meaningEn,
            @Param("exampleSentence") String exampleSentence,
            @Param("exampleTranslation") String exampleTranslation,
            @Param("tags") String tags,
            @Param("level") String level,
            @Param("updatedAt") Instant updatedAt
    );

    int deleteWord(@Param("id") String id);

    // --- word ↔ book membership ---

    List<VocabularyWordBookRow> selectBooksByWordIds(@Param("wordIds") List<String> wordIds);

    List<String> selectBookIdsByWordId(@Param("wordId") String wordId);

    /** Appends the word at the end of the book; existing links are never re-ordered. */
    int insertWordBook(
            @Param("bookId") String bookId,
            @Param("wordId") String wordId,
            @Param("createdAt") Instant createdAt
    );

    int deleteWordBooksNotIn(
            @Param("wordId") String wordId,
            @Param("bookIds") List<String> bookIds
    );

    int deleteAllWordBooks(@Param("wordId") String wordId);

    // --- word books ---

    List<VocabularyBookDetailRow> selectBooks();

    VocabularyBookDetailRow selectBookById(@Param("bookId") String bookId);

    String selectBookIdBySlug(@Param("slug") String slug);

    long countBooks();

    Integer selectMaxSortOrder();

    int insertBook(
            @Param("id") String id,
            @Param("slug") String slug,
            @Param("name") String name,
            @Param("description") String description,
            @Param("examType") String examType,
            @Param("level") String level,
            @Param("source") String source,
            @Param("sortOrder") int sortOrder,
            @Param("builtIn") boolean builtIn,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    int updateBook(
            @Param("id") String id,
            @Param("name") String name,
            @Param("description") String description,
            @Param("examType") String examType,
            @Param("level") String level,
            @Param("source") String source,
            @Param("sortOrder") int sortOrder,
            @Param("updatedAt") Instant updatedAt
    );

    /**
     * Drops the per-book study plans when the book itself is deleted.
     *
     * <p>{@code vocab_settings} 的主键是 {@code (user_id, book_id)}，book_id 不能置 NULL，
     * 只能整行删除；学习流水（vocab_reviews / vocab_answer_logs）保持不动。
     */
    int clearBookSelection(@Param("bookId") String bookId);

    int deleteBook(@Param("bookId") String bookId);
}