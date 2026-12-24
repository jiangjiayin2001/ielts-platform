package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.mapper.AdminPaperMapper;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link AdminPaperRepository}; SQL lives in
 * {@code mappers/admin/AdminPaperMapper.xml}.
 */
@Repository
public class MyBatisAdminPaperRepository implements AdminPaperRepository {

    private final AdminPaperMapper mapper;

    public MyBatisAdminPaperRepository(AdminPaperMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ExamPaperRow> findPapers(
            String pattern, String module, String skill, String sourcePattern, int limit, long offset) {
        return mapper.selectPapers(pattern, module, skill, sourcePattern, limit, offset);
    }

    @Override
    public long countPapers(String pattern, String module, String skill, String sourcePattern) {
        return mapper.countPapers(pattern, module, skill, sourcePattern);
    }

    @Override
    public Optional<ExamPaperRow> findPaper(UUID paperId) {
        return Optional.ofNullable(mapper.selectPaper(paperId.toString()));
    }

    @Override
    public List<PaperSkillSummaryRow> findSkillSummaries(List<UUID> paperIds) {
        if (paperIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectSkillSummaries(paperIds.stream().map(UUID::toString).toList());
    }

    @Override
    public void createPaper(ExamPaperRow paper) {
        mapper.insertPaper(
                paper.id().toString(),
                paper.title(),
                paper.module().name(),
                paper.licenseStatus().name(),
                paper.description(),
                paper.sourceLabel(),
                paper.createdAt());
    }

    @Override
    public int updatePaper(ExamPaperRow paper) {
        return mapper.updatePaper(
                paper.id().toString(),
                paper.title(),
                paper.module().name(),
                paper.licenseStatus().name(),
                paper.description(),
                paper.sourceLabel());
    }

    @Override
    public int countSessionsByPaperId(UUID paperId) {
        return mapper.countSessionsByPaperId(paperId.toString());
    }

    @Override
    public int deletePaper(UUID paperId) {
        return mapper.deletePaper(paperId.toString());
    }

    @Override
    public List<PaperPartRow> findParts(UUID paperId) {
        return mapper.selectParts(paperId.toString());
    }

    @Override
    public List<PaperQuestionRow> findQuestions(UUID paperId) {
        return mapper.selectQuestions(paperId.toString());
    }

    @Override
    public List<Integer> findExistingQuestionNumbers(UUID paperId, String skill) {
        return mapper.selectExistingQuestionNumbers(paperId.toString(), skill);
    }

    @Override
    public int countPartsByOrder(UUID paperId, String skill, int partOrder) {
        return mapper.countPartsByOrder(paperId.toString(), skill, partOrder);
    }

    @Override
    public void createPart(PaperPartRow part, String licenseStatus, int contentVersion, Instant createdAt) {
        mapper.insertPart(
                part.id().toString(),
                part.paperId().toString(),
                part.partOrder(),
                part.partLabel(),
                part.title(),
                part.skill().name(),
                part.level(),
                part.audioUrl(),
                part.instructions(),
                part.passageText(),
                part.durationSeconds(),
                contentVersion,
                licenseStatus,
                createdAt);
    }

    @Override
    public void createQuestion(UUID partId, PaperQuestionRow question, Instant createdAt) {
        mapper.insertQuestion(
                question.id().toString(),
                partId.toString(),
                question.number(),
                question.seq(),
                question.type().name(),
                question.contentJson(),
                question.answerJson(),
                question.explanationJson(),
                createdAt);
    }
}
