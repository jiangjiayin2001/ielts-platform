package com.ielts.platform.business.writing.repository;

import com.ielts.platform.business.writing.domain.WritingReviewRow;
import com.ielts.platform.business.writing.mapper.WritingReviewMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link WritingReviewRepository}; SQL lives in
 * {@code mappers/writing/WritingReviewMapper.xml}.
 */
@Repository
public class MyBatisWritingReviewRepository implements WritingReviewRepository {

    private final WritingReviewMapper mapper;

    public MyBatisWritingReviewRepository(WritingReviewMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void insert(WritingReviewRow row) {
        mapper.insert(
                row.id().toString(),
                row.userId().toString(),
                row.sessionId() == null ? null : row.sessionId().toString(),
                row.questionId() == null ? null : row.questionId().toString(),
                row.taskType().name(),
                row.promptText(),
                row.essayText(),
                row.essayHash(),
                row.wordCount(),
                row.status().name(),
                row.attemptCount(),
                row.nextAttemptAt(),
                row.rootId() == null ? null : row.rootId().toString(),
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    @Override
    public Optional<WritingReviewRow> findByIdAndUserId(UUID id, UUID userId) {
        return Optional.ofNullable(mapper.selectByIdAndUserId(id.toString(), userId.toString()));
    }

    @Override
    public Optional<WritingReviewRow> findByUserHashAndVersion(UUID userId, String essayHash, int version) {
        return Optional.ofNullable(mapper.selectByUserHashAndVersion(
                userId.toString(), essayHash, version));
    }

    @Override
    public List<WritingReviewRow> findRecentByUserId(UUID userId, int limit) {
        return mapper.selectByUserId(userId.toString(), limit);
    }

    @Override
    public Optional<WritingReviewRow> findCompletedByRootAndVersion(UUID userId, UUID rootId, int version) {
        return Optional.ofNullable(mapper.selectCompletedByRootAndVersion(
                userId.toString(), rootId.toString(), version));
    }

    @Override
    public List<WritingReviewRow> findPending(Instant now, int limit) {
        return mapper.selectPending(now, limit);
    }

    @Override
    public int claimPending(UUID id, Instant now) {
        return mapper.claimPending(id.toString(), now);
    }

    @Override
    public int markCompleted(
            UUID id,
            String reportJson,
            String modelId,
            String rubricVersion,
            Instant completedAt
    ) {
        return mapper.markCompleted(
                id.toString(), reportJson, modelId, rubricVersion, completedAt);
    }

    @Override
    public int markRetry(UUID id, Instant nextAttemptAt, Instant updatedAt) {
        return mapper.markRetry(id.toString(), nextAttemptAt, updatedAt);
    }

    @Override
    public int markFailed(UUID id, String errorMessage, Instant updatedAt) {
        return mapper.markFailed(id.toString(), errorMessage, updatedAt);
    }
}
