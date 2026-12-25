package com.ielts.platform.business.practice.mapper;

import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for whole-paper mock exams (student side, ADR 0007: no MyBatis-Plus).
 * All SQL lives in {@code mappers/practice/PaperMapper.xml} with enumerated columns and bound
 * parameters.
 */
@Mapper
public interface PaperMapper {

    List<ExamPaperRow> selectPapersWithParts();

    /** Aggregated skill summaries for the given paper ids (never called with an empty list). */
    List<PaperSkillSummaryRow> selectSkillSummaries(@Param("paperIds") List<String> paperIds);

    /** Whole-paper sessions of one learner, newest started first, for per-skill progress. */
    List<PaperSessionProgressRow> selectPaperSessionProgress(@Param("userId") String userId);

    ExamPaperRow selectPaper(@Param("id") String id);

    PracticeSessionRow selectSession(
            @Param("sessionId") String sessionId,
            @Param("userId") String userId);

    PracticeSessionRow selectInProgressSession(
            @Param("userId") String userId,
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("status") String status);

    List<PaperPartRow> selectPaperParts(
            @Param("paperId") String paperId,
            @Param("skill") String skill);

    List<PaperQuestionRow> selectPaperQuestions(
            @Param("paperId") String paperId,
            @Param("skill") String skill);

    Integer selectMaxPartDuration(
            @Param("paperId") String paperId,
            @Param("skill") String skill);

    int insertSession(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("status") String status,
            @Param("totalQuestions") int totalQuestions,
            @Param("startedAt") Instant startedAt,
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("timeLimitSeconds") Integer timeLimitSeconds);

    List<PracticeAnswerRow> selectAnswers(@Param("sessionId") String sessionId);

    /** Draft-save or graded upsert on {@code UNIQUE(session_id, question_id)}. */
    int upsertAnswer(
            @Param("id") String id,
            @Param("sessionId") String sessionId,
            @Param("questionId") String questionId,
            @Param("answerJson") String answerJson,
            @Param("isCorrect") Boolean isCorrect,
            @Param("createdAt") Instant createdAt);

    int markSubmitted(
            @Param("sessionId") String sessionId,
            @Param("userId") String userId,
            @Param("expectedStatus") String expectedStatus,
            @Param("submittedStatus") String submittedStatus,
            @Param("correctCount") int correctCount,
            @Param("elapsedSeconds") int elapsedSeconds,
            @Param("submittedAt") Instant submittedAt);
}
