package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.QuestionType;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence boundary for administrator exam-paper management. */
public interface AdminPaperRepository {

    List<ExamPaperRow> findPapers(
            String pattern, String module, String skill, String sourcePattern, int limit, long offset);

    long countPapers(String pattern, String module, String skill, String sourcePattern);

    Optional<ExamPaperRow> findPaper(UUID paperId);

    List<PaperSkillSummaryRow> findSkillSummaries(List<UUID> paperIds);

    void createPaper(ExamPaperRow paper);

    int updatePaper(ExamPaperRow paper);

    int countSessionsByPaperId(UUID paperId);

    int deletePaper(UUID paperId);

    List<PaperPartRow> findParts(UUID paperId);

    List<PaperQuestionRow> findQuestions(UUID paperId);

    List<Integer> findExistingQuestionNumbers(UUID paperId, String skill);

    int countPartsByOrder(UUID paperId, String skill, int partOrder);

    void createPart(PaperPartRow part, String licenseStatus, int contentVersion, Instant createdAt);

    void createQuestion(UUID partId, PaperQuestionRow question, Instant createdAt);

    /** T58: edits one question inside a paper part. */
    void updatePartQuestion(
            UUID partId,
            UUID questionId,
            Integer number,
            int seq,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson);

    /** T58: deletes one question inside a paper part. */
    void deletePartQuestion(UUID partId, UUID questionId);

    /** T58: updates only number/seq while renumbering a part after deletion. */
    void updatePartQuestionPosition(UUID partId, UUID questionId, int number, int seq);

    /** T58: fetches selected bank questions by id (source order restored by the service). */
    List<PaperQuestionRow> findBankQuestions(List<UUID> questionIds);

    /** T58: creates a standalone question set (extract-to-bank). */
    void createStandaloneQuestionSet(AdminQuestionSetWriteRow row);

    /** T58: deletes one part; questions cascade at the database level. */
    int deletePart(UUID paperId, UUID partId);

    /** T58: two-phase part_order compaction within one paper + skill after part deletion. */
    void compactPartOrdersAfterDelete(UUID paperId, String skill, int deletedPartOrder, int offset);
}
