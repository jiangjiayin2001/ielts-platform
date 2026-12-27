package com.ielts.platform.business.practice.repository;

import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port of the practice slice. Every method that touches learner data takes the user id
 * explicitly so ownership can never be inferred from request input alone.
 */
public interface PracticeRepository {

    List<QuestionSetRow> findQuestionSets();

    Optional<QuestionSetRow> findQuestionSet(UUID questionSetId);

    List<QuestionRow> findQuestions(UUID questionSetId);

    Optional<QuestionRow> findQuestion(UUID questionId);

    Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId);

    List<PracticeAnswerRow> findAnswers(UUID sessionId);

    List<QuestionSetProgressRow> findQuestionSetProgress(UUID userId);

    /** History of one learner in the given status, bounded by a positive limit (no offset). */
    List<PracticeHistoryRow> findSubmittedHistory(UUID userId, String status, int limit);

    void createSession(PracticeSessionRow session);

    /**
     * Performs the {@code IN_PROGRESS -> SUBMITTED} transition and returns the affected row count.
     * Zero means "unknown, not owned by this learner, or no longer in progress".
     */
    int submitSession(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt);

    void createAnswers(List<PracticeAnswerRow> answers);
}
