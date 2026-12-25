package com.ielts.platform.business.admin.practice.mapper;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator question-bank management (ADR 0007: no MyBatis-Plus).
 *
 * <p>All SQL lives in {@code classpath:mappers/admin/AdminPracticeMapper.xml} with enumerated
 * columns and bound parameters. Inserts take scalars because MyBatis property binding reads
 * JavaBean getters, which records do not expose.
 */
@Mapper
public interface AdminPracticeMapper {

    /** Bounded, title-filtered question set list. {@code pattern} is already escaped by LikePattern. */
    List<AdminQuestionSetRow> selectQuestionSets(
            @Param("pattern") String pattern,
            @Param("limit") int limit
    );

    AdminQuestionSetRow selectQuestionSet(@Param("id") String id);

    /**
     * Locks one question set row for the duration of the caller's transaction so concurrent
     * appends to the same set serialize on {@code seq} allocation.
     */
    AdminQuestionSetRow selectQuestionSetForUpdate(@Param("id") String id);

    List<QuestionRow> selectQuestions(@Param("questionSetId") String questionSetId);

    /** One question scoped to the parent set; returns null when not found in that set. */
    QuestionRow selectQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId
    );

    /** Returns {@code 0} when the set has no questions yet. */
    int selectMaxSeq(@Param("questionSetId") String questionSetId);

    int insertQuestionSet(
            @Param("id") String id,
            @Param("title") String title,
            @Param("skill") String skill,
            @Param("level") String level,
            @Param("audioUrl") String audioUrl,
            @Param("partLabel") String partLabel,
            @Param("instructions") String instructions,
            @Param("passageText") String passageText,
            @Param("scene") String scene,
            @Param("difficulty") String difficulty,
            @Param("sortOrder") int sortOrder,
            @Param("published") boolean published,
            @Param("sourceLabel") String sourceLabel,
            @Param("contentVersion") int contentVersion,
            @Param("licenseStatus") String licenseStatus,
            @Param("createdAt") Instant createdAt
    );

    int insertQuestion(
            @Param("id") String id,
            @Param("questionSetId") String questionSetId,
            @Param("seq") int seq,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson,
            @Param("createdAt") Instant createdAt
    );

    int updateQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("id") String id,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson
    );

    /** Returns 1 when at least one practice_answers row references the question, otherwise 0. */
    int selectQuestionAnswerExists(@Param("questionId") String questionId);

    int deleteQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("id") String id
    );

    /** First phase of seq compaction: moves affected rows above the deleted seq by a safe offset. */
    int shiftSeqsUp(
            @Param("questionSetId") String questionSetId,
            @Param("deletedSeq") int deletedSeq,
            @Param("offset") int offset
    );

    /** Second phase of seq compaction: moves the shifted rows down to their final seq. */
    int shiftSeqsDown(
            @Param("questionSetId") String questionSetId,
            @Param("deletedSeq") int deletedSeq,
            @Param("offset") int offset
    );
}
