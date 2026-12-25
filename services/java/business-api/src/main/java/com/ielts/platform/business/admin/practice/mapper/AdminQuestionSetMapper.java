package com.ielts.platform.business.admin.practice.mapper;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator question-set library (ADR 0007: no MyBatis-Plus).
 * All SQL lives in {@code classpath:mappers/admin/AdminQuestionSetMapper.xml} with enumerated
 * columns and bound parameters.
 */
@Mapper
public interface AdminQuestionSetMapper {

    /** Bounded page of question sets; {@code pattern} is already escaped by LikePattern. */
    List<AdminQuestionSetListRow> selectQuestionSets(
            @Param("skill") String skill,
            @Param("paperId") String paperId,
            @Param("pattern") String pattern,
            @Param("published") Boolean published,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    long countQuestionSets(
            @Param("skill") String skill,
            @Param("paperId") String paperId,
            @Param("pattern") String pattern,
            @Param("published") Boolean published
    );

    AdminQuestionSetListRow selectQuestionSet(@Param("id") String id);

    int updateQuestionSet(
            @Param("id") String id,
            @Param("title") String title,
            @Param("scene") String scene,
            @Param("difficulty") String difficulty,
            @Param("published") boolean published,
            @Param("sortOrder") int sortOrder,
            @Param("partLabel") String partLabel,
            @Param("instructions") String instructions,
            @Param("passageText") String passageText,
            @Param("sourceLabel") String sourceLabel,
            @Param("audioUrl") String audioUrl,
            @Param("level") String level,
            @Param("updatedAt") Instant updatedAt
    );

    List<AdminQuestionSetQuestionBriefRow> selectQuestionBriefs(
            @Param("questionSetId") String questionSetId
    );

    int deleteQuestions(@Param("questionSetId") String questionSetId);

    int deleteQuestionSet(@Param("id") String id);

    int insertQuestionSet(
            @Param("id") String id,
            @Param("title") String title,
            @Param("skill") String skill,
            @Param("level") String level,
            @Param("audioUrl") String audioUrl,
            @Param("instructions") String instructions,
            @Param("passageText") String passageText,
            @Param("durationSeconds") Integer durationSeconds,
            @Param("scene") String scene,
            @Param("sourceLabel") String sourceLabel,
            @Param("contentVersion") int contentVersion,
            @Param("licenseStatus") String licenseStatus,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    List<QuestionRow> selectQuestionRows(@Param("questionSetId") String questionSetId);

    QuestionRow selectQuestionRow(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId);

    int selectMaxSeq(@Param("questionSetId") String questionSetId);

    int insertSetQuestion(
            @Param("id") String id,
            @Param("questionSetId") String questionSetId,
            @Param("seq") int seq,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson,
            @Param("createdAt") Instant createdAt
    );

    int updateSetQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId,
            @Param("seq") int seq,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson
    );

    int deleteSetQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId);

    int touchQuestionSet(@Param("id") String id, @Param("updatedAt") Instant updatedAt);

    int shiftQuestionSeqsUp(
            @Param("questionSetId") String questionSetId,
            @Param("deletedSeq") int deletedSeq,
            @Param("offset") int offset);

    int shiftQuestionSeqsDown(
            @Param("questionSetId") String questionSetId,
            @Param("deletedSeq") int deletedSeq,
            @Param("offset") int offset);
}
