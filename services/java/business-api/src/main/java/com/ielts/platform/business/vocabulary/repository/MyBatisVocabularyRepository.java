package com.ielts.platform.business.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.mapper.VocabularyMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link VocabularyRepository}; SQL lives in
 * {@code mappers/vocabulary/VocabularyMapper.xml}.
 */
@Repository
public class MyBatisVocabularyRepository implements VocabularyRepository {

    private final VocabularyMapper mapper;

    public MyBatisVocabularyRepository(VocabularyMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<VocabularyTodayRow> findDueWords(UUID userId, Instant now, int limit) {
        return mapper.selectDueWords(userId.toString(), now, limit);
    }

    @Override
    public List<VocabularyTodayRow> findNewWords(UUID userId, int limit) {
        return mapper.selectNewWords(userId.toString(), limit);
    }

    @Override
    public Optional<VocabularyWordRow> findWord(UUID wordId) {
        return Optional.ofNullable(mapper.selectWord(wordId.toString()));
    }

    @Override
    public Optional<VocabularyProgressRow> findProgress(UUID userId, UUID wordId) {
        return Optional.ofNullable(mapper.selectProgress(userId.toString(), wordId.toString()));
    }

    @Override
    public void upsertProgress(VocabularyProgressRow progress) {
        mapper.upsertProgress(
                progress.id().toString(),
                progress.userId().toString(),
                progress.wordId().toString(),
                progress.stage(),
                progress.nextReviewAt(),
                progress.correctCount(),
                progress.wrongCount(),
                progress.lastResult(),
                progress.createdAt(),
                progress.updatedAt());
    }

    @Override
    public int countTotalWords() {
        return mapper.countTotalWords();
    }

    @Override
    public int countDue(UUID userId, Instant now) {
        return mapper.countDue(userId.toString(), now);
    }

    @Override
    public int countNew(UUID userId) {
        return mapper.countNew(userId.toString());
    }

    @Override
    public int countStarted(UUID userId) {
        return mapper.countStarted(userId.toString());
    }

    @Override
    public int countLearning(UUID userId) {
        return mapper.countLearning(userId.toString());
    }

    @Override
    public int countMastered(UUID userId) {
        return mapper.countMastered(userId.toString());
    }

    @Override
    public int countTodayReviewed(UUID userId, Instant startOfDay, Instant endOfDay) {
        return mapper.countTodayReviewed(userId.toString(), startOfDay, endOfDay);
    }

    @Override
    public Optional<VocabularyFavoriteRow> findFavorite(UUID userId, UUID wordId) {
        return Optional.ofNullable(mapper.selectFavorite(userId.toString(), wordId.toString()));
    }

    @Override
    public void insertFavoriteIfAbsent(VocabularyFavoriteRow favorite) {
        mapper.insertFavorite(
                favorite.id().toString(),
                favorite.userId().toString(),
                favorite.wordId().toString(),
                favorite.note(),
                favorite.createdAt());
    }

    @Override
    public int deleteFavorite(UUID userId, UUID wordId) {
        return mapper.deleteFavorite(userId.toString(), wordId.toString());
    }

    @Override
    public List<VocabularyFavoriteItemRow> findFavorites(UUID userId, int limit) {
        return mapper.selectFavorites(userId.toString(), limit);
    }

    @Override
    public int countFavorites(UUID userId) {
        return mapper.countFavorites(userId.toString());
    }

    @Override
    public List<VocabularyNotebookRow> findNotebook(UUID userId, int limit) {
        return mapper.selectNotebook(userId.toString(), limit);
    }

    @Override
    public int countNotebook(UUID userId) {
        return mapper.countNotebook(userId.toString());
    }
}
