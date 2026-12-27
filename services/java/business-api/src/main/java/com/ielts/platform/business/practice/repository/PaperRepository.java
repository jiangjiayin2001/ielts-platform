package com.ielts.platform.business.practice.repository;

import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port of whole-paper mock exams (student side). Every learner read and write takes
 * the user id explicitly so ownership can never be inferred from request input.
 */
public interface PaperRepository {

    List<ExamPaperRow> findPapersWithParts();

    List<PaperSkillSummaryRow> findSkillSummaries(List<UUID> paperIds);

    /** Whole-paper sessions of one learner (submitted and in-progress) for per-skill progress. */
    List<PaperSessionProgressRow> findPaperSessionProgress(UUID userId);

    Optional<ExamPaperRow> findPaper(UUID paperId);

    Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId);

    Optional<PracticeSessionRow> findInProgressSession(UUID userId, UUID paperId, String skill);

    List<PaperPartRow> findParts(UUID paperId, String skill);

    List<PaperQuestionRow> findQuestions(UUID paperId, String skill);

    Integer findMaxPartDuration(UUID paperId, String skill);

    void createSession(PracticeSessionRow session);

    List<PracticeAnswerRow> findAnswers(UUID sessionId);

    /** Upserts one answer on {@code UNIQUE(session_id, question_id)}; {@code isCorrect} may be null. */
    void upsertAnswer(UUID sessionId, UUID questionId, String answerJson, Boolean isCorrect, Instant now);

    /** Conditional {@code IN_PROGRESS -> SUBMITTED}; 0 means unknown, foreign or already submitted. */
    int markSubmitted(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt);
}
