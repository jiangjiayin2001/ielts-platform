package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.admin.practice.mapper.AdminPracticeMapper;
import com.ielts.platform.business.practice.domain.QuestionRow;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link AdminPracticeRepository}. Business rules live in the
 * service; all SQL lives in {@code mappers/admin/AdminPracticeMapper.xml}.
 */
@Repository
public class MyBatisAdminPracticeRepository implements AdminPracticeRepository {

    private static final int INITIAL_CONTENT_VERSION = 1;

    private final AdminPracticeMapper mapper;

    public MyBatisAdminPracticeRepository(AdminPracticeMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AdminQuestionSetRow> findQuestionSets(String pattern, int limit) {
        return mapper.selectQuestionSets(pattern, limit);
    }

    @Override
    public Optional<AdminQuestionSetRow> findQuestionSet(UUID questionSetId) {
        return Optional.ofNullable(mapper.selectQuestionSet(questionSetId.toString()));
    }

    @Override
    public Optional<AdminQuestionSetRow> lockQuestionSet(UUID questionSetId) {
        return Optional.ofNullable(mapper.selectQuestionSetForUpdate(questionSetId.toString()));
    }

    @Override
    public List<QuestionRow> findQuestions(UUID questionSetId) {
        return mapper.selectQuestions(questionSetId.toString());
    }

    @Override
    public int findMaxSeq(UUID questionSetId) {
        return mapper.selectMaxSeq(questionSetId.toString());
    }

    @Override
    public void createQuestionSet(AdminQuestionSetRow questionSet) {
        mapper.insertQuestionSet(
                questionSet.id().toString(),
                questionSet.title(),
                questionSet.skill().name(),
                questionSet.level(),
                questionSet.audioUrl(),
                INITIAL_CONTENT_VERSION,
                questionSet.licenseStatus().name(),
                questionSet.createdAt());
    }

    @Override
    public void createQuestion(UUID questionSetId, QuestionRow question, Instant createdAt) {
        mapper.insertQuestion(
                question.id().toString(),
                questionSetId.toString(),
                question.seq(),
                question.type().name(),
                question.contentJson(),
                question.answerJson(),
                question.explanationJson(),
                createdAt);
    }
}
