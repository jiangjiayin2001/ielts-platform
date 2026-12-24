package com.ielts.platform.business.admin.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for administrator vocabulary management. */
public interface AdminVocabularyRepository {

    List<VocabularyWordRow> findWords(String pattern, String level, int limit, long offset);

    long countWords(String pattern, String level);

    Optional<VocabularyWordRow> findWord(UUID wordId);

    /** Case-insensitive exact spelling lookup for duplicate detection. */
    Optional<VocabularyWordRow> findWordByText(String word);

    void createWord(VocabularyWordRow word);

    int updateWord(VocabularyWordRow word);

    int deleteWord(UUID wordId);
}
