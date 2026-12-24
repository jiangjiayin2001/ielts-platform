package com.ielts.platform.business.admin.vocabulary.mapper;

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
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    long countWords(
            @Param("pattern") String pattern,
            @Param("level") String level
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
}
