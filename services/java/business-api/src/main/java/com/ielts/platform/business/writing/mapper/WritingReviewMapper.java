package com.ielts.platform.business.writing.mapper;

import com.ielts.platform.business.writing.domain.WritingReviewRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for the writing-review slice (T39, ADR 0007: no MyBatis-Plus). All SQL
 * lives in {@code classpath:mappers/writing/WritingReviewMapper.xml} with enumerated columns and
 * bound parameters (no dollar-brace substitution). Every learner query is scoped by user_id.
 */
@Mapper
public interface WritingReviewMapper {

    int insert(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("sessionId") String sessionId,
            @Param("questionId") String questionId,
            @Param("taskType") String taskType,
            @Param("promptText") String promptText,
            @Param("essayText") String essayText,
            @Param("essayHash") String essayHash,
            @Param("wordCount") int wordCount,
            @Param("status") String status,
            @Param("attemptCount") int attemptCount,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("rootId") String rootId,
            @Param("version") int version,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    WritingReviewRow selectByIdAndUserId(
            @Param("id") String id,
            @Param("userId") String userId
    );

    WritingReviewRow selectByUserHashAndVersion(
            @Param("userId") String userId,
            @Param("essayHash") String essayHash,
            @Param("version") int version
    );

    List<WritingReviewRow> selectByUserId(
            @Param("userId") String userId,
            @Param("limit") int limit
    );

    WritingReviewRow selectCompletedByRootAndVersion(
            @Param("userId") String userId,
            @Param("rootId") String rootId,
            @Param("version") int version
    );

    List<WritingReviewRow> selectPending(
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    int claimPending(
            @Param("id") String id,
            @Param("now") Instant now
    );

    int markCompleted(
            @Param("id") String id,
            @Param("reportJson") String reportJson,
            @Param("modelId") String modelId,
            @Param("rubricVersion") String rubricVersion,
            @Param("completedAt") Instant completedAt
    );

    int markRetry(
            @Param("id") String id,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("updatedAt") Instant updatedAt
    );

    int markFailed(
            @Param("id") String id,
            @Param("errorMessage") String errorMessage,
            @Param("updatedAt") Instant updatedAt
    );
}
