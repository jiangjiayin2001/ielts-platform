package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.admin.practice.mapper.AdminQuestionSetMapper;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link AdminQuestionSetRepository}. Business rules live in
 * {@code AdminQuestionSetService}; all SQL lives in {@code mappers/admin/AdminQuestionSetMapper.xml}.
 */
@Repository
public class MyBatisAdminQuestionSetRepository implements AdminQuestionSetRepository {

    private final AdminQuestionSetMapper mapper;

    public MyBatisAdminQuestionSetRepository(AdminQuestionSetMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AdminQuestionSetListRow> findQuestionSets(
            String skill,
            UUID paperId,
            String pattern,
            Boolean published,
            int limit,
            int offset
    ) {
        return mapper.selectQuestionSets(
                skill, paperId == null ? null : paperId.toString(), pattern, published, limit, offset);
    }

    @Override
    public long countQuestionSets(String skill, UUID paperId, String pattern, Boolean published) {
        return mapper.countQuestionSets(
                skill, paperId == null ? null : paperId.toString(), pattern, published);
    }

    @Override
    public Optional<AdminQuestionSetListRow> findQuestionSet(UUID questionSetId) {
        return Optional.ofNullable(mapper.selectQuestionSet(questionSetId.toString()));
    }

    @Override
    public int updateQuestionSet(
            UUID questionSetId,
            String title,
            String scene,
            String difficulty,
            boolean published,
            int sortOrder,
            String partLabel,
            String instructions,
            String passageText,
            String sourceLabel,
            String audioUrl,
            String level,
            Instant updatedAt
    ) {
        return mapper.updateQuestionSet(
                questionSetId.toString(),
                title,
                scene,
                difficulty,
                published,
                sortOrder,
                partLabel,
                instructions,
                passageText,
                sourceLabel,
                audioUrl,
                level,
                updatedAt);
    }

    @Override
    public List<AdminQuestionSetQuestionBriefRow> findQuestionBriefs(UUID questionSetId) {
        return mapper.selectQuestionBriefs(questionSetId.toString());
    }

    @Override
    public int deleteQuestions(UUID questionSetId) {
        return mapper.deleteQuestions(questionSetId.toString());
    }

    @Override
    public int deleteQuestionSet(UUID questionSetId) {
        return mapper.deleteQuestionSet(questionSetId.toString());
    }

    @Override
    public void createQuestionSet(AdminQuestionSetWriteRow row) {
        mapper.insertQuestionSet(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                row.audioUrl(),
                row.instructions(),
                row.passageText(),
                row.durationSeconds(),
                row.scene(),
                row.sourceLabel(),
                1,
                "UNRATED",
                row.createdAt(),
                row.createdAt());
    }

    @Override
    public List<QuestionRow> findQuestions(UUID questionSetId) {
        return mapper.selectQuestionRows(questionSetId.toString());
    }

    @Override
    public Optional<QuestionRow> findQuestion(UUID questionSetId, UUID questionId) {
        return Optional.ofNullable(
                mapper.selectQuestionRow(questionSetId.toString(), questionId.toString()));
    }

    @Override
    public int findMaxSeq(UUID questionSetId) {
        return mapper.selectMaxSeq(questionSetId.toString());
    }

    @Override
    public void createQuestion(UUID questionSetId, QuestionRow question, Instant createdAt) {
        mapper.insertSetQuestion(
                question.id().toString(),
                questionSetId.toString(),
                question.seq(),
                question.type().name(),
                question.contentJson(),
                question.answerJson(),
                question.explanationJson(),
                createdAt);
    }

    @Override
    public void updateQuestion(
            UUID questionSetId,
            UUID questionId,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson,
            int seq,
            Instant updatedAt
    ) {
        mapper.updateSetQuestion(
                questionSetId.toString(),
                questionId.toString(),
                seq,
                type.name(),
                contentJson,
                answerJson,
                explanationJson);
        mapper.touchQuestionSet(questionSetId.toString(), updatedAt);
    }

    @Override
    public void deleteQuestion(UUID questionSetId, UUID questionId) {
        mapper.deleteSetQuestion(questionSetId.toString(), questionId.toString());
    }

    @Override
    public void compactSeqsAfterDelete(UUID questionSetId, int deletedSeq, int offset) {
        mapper.shiftQuestionSeqsUp(questionSetId.toString(), deletedSeq, offset);
        mapper.shiftQuestionSeqsDown(questionSetId.toString(), deletedSeq, offset);
    }

    @Override
    public void touchQuestionSet(UUID questionSetId, Instant updatedAt) {
        mapper.touchQuestionSet(questionSetId.toString(), updatedAt);
    }
}
