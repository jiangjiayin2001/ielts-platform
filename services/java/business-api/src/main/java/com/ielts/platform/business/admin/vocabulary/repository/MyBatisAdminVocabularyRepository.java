package com.ielts.platform.business.admin.vocabulary.repository;

import com.ielts.platform.business.admin.vocabulary.mapper.AdminVocabularyMapper;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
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
    public List<VocabularyWordRow> findWords(String pattern, String level, int limit, long offset) {
        return mapper.selectWords(pattern, level, limit, offset);
    }

    @Override
    public long countWords(String pattern, String level) {
        return mapper.countWords(pattern, level);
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
}
