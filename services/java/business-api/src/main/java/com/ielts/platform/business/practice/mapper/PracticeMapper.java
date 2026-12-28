package com.ielts.platform.business.practice.mapper;

import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for the practice slice (ADR 0007: no MyBatis-Plus, no JPA).
 *
 * <p>Every statement is written by hand in {@code mappers/practice/PracticeMapper.xml} with
 * enumerated columns and bound parameters. Inserts take scalars instead of record instances
 * because MyBatis property binding reads JavaBean getters, which records do not expose.
 */
@Mapper
public interface PracticeMapper {

    List<QuestionSetRow> selectQuestionSets();

    QuestionSetRow selectQuestionSet(@Param("id") String questionSetId);

    List<QuestionRow> selectQuestions(@Param("questionSetId") String questionSetId);

    QuestionRow selectQuestion(@Param("questionId") String questionId);

    PracticeSessionRow selectSession(
            @Param("sessionId") String sessionId,
            @Param("userId") String userId);

    List<PracticeAnswerRow> selectAnswers(@Param("sessionId") String sessionId);

    /** Session progress rows of one learner on standalone question sets (never paper sessions). */
    List<QuestionSetProgressRow> selectQuestionSetProgress(@Param("userId") String userId);

    /**
     * Bounded history of submitted attempts owned by one learner. Only {@code limit} is applied
     * (no offset) to avoid deep-pagination scans of the {@code (user_id, started_at)} index.
     */
    List<PracticeHistoryRow> selectSubmittedHistory(
            @Param("userId") String userId,
            @Param("status") String status,
            @Param("limit") int limit,
            @Param("missingTitle") String missingTitle);

    int insertSession(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("questionSetId") String questionSetId,
            @Param("status") String status,
            @Param("totalQuestions") int totalQuestions,
            @Param("startedAt") Instant startedAt,
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("timeLimitSeconds") Integer timeLimitSeconds);

    /**
     * Conditional submit (ADR 0004): 1 row means this call performed the transition, 0 rows means
     * the attempt is unknown, owned by someone else, or already submitted.
     */
    int markSubmitted(
            @Param("sessionId") String sessionId,
            @Param("userId") String userId,
            @Param("expectedStatus") String expectedStatus,
            @Param("submittedStatus") String submittedStatus,
            @Param("correctCount") int correctCount,
            @Param("elapsedSeconds") int elapsedSeconds,
            @Param("submittedAt") Instant submittedAt);

    int insertAnswer(
            @Param("id") String id,
            @Param("sessionId") String sessionId,
            @Param("questionId") String questionId,
            @Param("answerJson") String answerJson,
            @Param("isCorrect") Boolean isCorrect,
            @Param("createdAt") Instant createdAt);
}
