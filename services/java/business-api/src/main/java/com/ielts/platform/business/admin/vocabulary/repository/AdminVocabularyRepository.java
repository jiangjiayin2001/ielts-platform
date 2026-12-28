package com.ielts.platform.business.admin.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyBookDetailRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for administrator vocabulary management. */
public interface AdminVocabularyRepository {

    List<VocabularyWordRow> findWords(String pattern, String level, UUID bookId, int limit, long offset);

    long countWords(String pattern, String level, UUID bookId);

    Optional<VocabularyWordRow> findWord(UUID wordId);

    /** Case-insensitive exact spelling lookup for duplicate detection. */
    Optional<VocabularyWordRow> findWordByText(String word);

    void createWord(VocabularyWordRow word);

    int updateWord(VocabularyWordRow word);

    int deleteWord(UUID wordId);

    // --- word ↔ book membership ---

    /** All (word → book) links for the given words, ordered by the books' display order. */
    List<VocabularyWordBookRow> findBooksByWordIds(List<UUID> wordIds);

    List<UUID> findBookIdsByWordId(UUID wordId);

    /**
     * Replaces the word's book membership with {@code bookIds}. Books that stay keep their
     * original position (seq); newly added books get the word appended at the end.
     */
    void replaceWordBooks(UUID wordId, List<UUID> bookIds, Instant now);

    // --- word books ---

    List<VocabularyBookDetailRow> findAllBooks();

    Optional<VocabularyBookDetailRow> findBook(UUID bookId);

    boolean bookSlugExists(String slug);

    long countBooks();

    /** Highest {@code sort_order} currently stored, or empty when no book exists yet. */
    Optional<Integer> findMaxSortOrder();

    void createBook(VocabularyBookDetailRow book);

    int updateBook(VocabularyBookDetailRow book);

    /** Clears learners' book selection where it points at {@code bookId} (they fall back to default). */
    int clearBookSelection(UUID bookId);

    int deleteBook(UUID bookId);
}