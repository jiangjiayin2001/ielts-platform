package com.ielts.platform.business.admin.practice.mapper;

import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator exam-paper management (T30 / ADR 0007). All SQL lives
 * in {@code mappers/admin/AdminPaperMapper.xml} with enumerated columns and bound parameters.
 */
@Mapper
public interface AdminPaperMapper {

    List<ExamPaperRow> selectPapers(
            @Param("pattern") String pattern,
            @Param("module") String module,
            @Param("skill") String skill,
            @Param("sourcePattern") String sourcePattern,
            @Param("limit") int limit,
            @Param("offset") long offset);

    long countPapers(
            @Param("pattern") String pattern,
            @Param("module") String module,
            @Param("skill") String skill,
            @Param("sourcePattern") String sourcePattern);

    ExamPaperRow selectPaper(@Param("id") String id);

    List<PaperSkillSummaryRow> selectSkillSummaries(@Param("paperIds") List<String> paperIds);

    int insertPaper(
            @Param("id") String id,
            @Param("title") String title,
            @Param("module") String module,
            @Param("licenseStatus") String licenseStatus,
            @Param("description") String description,
            @Param("sourceLabel") String sourceLabel,
            @Param("createdAt") Instant createdAt);

    int updatePaper(
            @Param("id") String id,
            @Param("title") String title,
            @Param("module") String module,
            @Param("licenseStatus") String licenseStatus,
            @Param("description") String description,
            @Param("sourceLabel") String sourceLabel);

    int countSessionsByPaperId(@Param("paperId") String paperId);

    int deletePaper(@Param("paperId") String paperId);

    List<PaperPartRow> selectParts(@Param("paperId") String paperId);

    List<PaperQuestionRow> selectQuestions(@Param("paperId") String paperId);

    List<Integer> selectExistingQuestionNumbers(
            @Param("paperId") String paperId,
            @Param("skill") String skill);

    int countPartsByOrder(
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("partOrder") int partOrder);

    int insertPart(
            @Param("id") String id,
            @Param("paperId") String paperId,
            @Param("partOrder") int partOrder,
            @Param("partLabel") String partLabel,
            @Param("title") String title,
            @Param("skill") String skill,
            @Param("level") String level,
            @Param("audioUrl") String audioUrl,
            @Param("instructions") String instructions,
            @Param("passageText") String passageText,
            @Param("durationSeconds") Integer durationSeconds,
            @Param("contentVersion") int contentVersion,
            @Param("licenseStatus") String licenseStatus,
            @Param("createdAt") Instant createdAt);

    int insertQuestion(
            @Param("id") String id,
            @Param("questionSetId") String questionSetId,
            @Param("number") Integer number,
            @Param("seq") int seq,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson,
            @Param("createdAt") Instant createdAt);

    int updatePartQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId,
            @Param("number") Integer number,
            @Param("seq") int seq,
            @Param("type") String type,
            @Param("contentJson") String contentJson,
            @Param("answerJson") String answerJson,
            @Param("explanationJson") String explanationJson);

    int deletePartQuestion(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId);

    int updatePartQuestionPosition(
            @Param("questionSetId") String questionSetId,
            @Param("questionId") String questionId,
            @Param("number") Integer number,
            @Param("seq") int seq);

    List<PaperQuestionRow> selectBankQuestions(@Param("questionIds") List<String> questionIds);

    int insertStandaloneQuestionSet(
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
            @Param("updatedAt") Instant updatedAt);

    int deletePart(
            @Param("paperId") String paperId,
            @Param("partId") String partId);

    int shiftPartOrdersUp(
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("deletedPartOrder") int deletedPartOrder,
            @Param("offset") int offset);

    int shiftPartOrdersDown(
            @Param("paperId") String paperId,
            @Param("skill") String skill,
            @Param("deletedPartOrder") int deletedPartOrder,
            @Param("offset") int offset);
}
