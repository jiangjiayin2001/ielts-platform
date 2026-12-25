package com.ielts.platform.business.admin.practice.mapper;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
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
}
