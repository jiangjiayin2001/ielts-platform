package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;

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
}
