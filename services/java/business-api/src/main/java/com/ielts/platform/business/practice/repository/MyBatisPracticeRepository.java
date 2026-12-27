package com.ielts.platform.business.practice.repository;

import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import com.ielts.platform.business.practice.mapper.PracticeMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * MyBatis implementation of {@link PracticeRepository}. Thin by design: it converts domain values
 * into mapper parameters and delegates all SQL to {@code mappers/practice/PracticeMapper.xml}.
 */
@Repository
public class MyBatisPracticeRepository implements PracticeRepository {

    private static final String MISSING_QUESTION_SET_TITLE = "已下架题集";

    private final PracticeMapper mapper;

    public MyBatisPracticeRepository(PracticeMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<QuestionSetRow> findQuestionSets() {
        return mapper.selectQuestionSets();
    }

    @Override
    public Optional<QuestionSetRow> findQuestionSet(UUID questionSetId) {
        return Optional.ofNullable(mapper.selectQuestionSet(questionSetId.toString()));
    }

    @Override
    public List<QuestionRow> findQuestions(UUID questionSetId) {
        return mapper.selectQuestions(questionSetId.toString());
    }

    @Override
    public Optional<QuestionRow> findQuestion(UUID questionId) {
        return Optional.ofNullable(mapper.selectQuestion(questionId.toString()));
    }

    @Override
    public Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId) {
        return Optional.ofNullable(mapper.selectSession(sessionId.toString(), userId.toString()));
    }

    @Override
    public List<PracticeAnswerRow> findAnswers(UUID sessionId) {
        return mapper.selectAnswers(sessionId.toString());
    }

    @Override
    public List<QuestionSetProgressRow> findQuestionSetProgress(UUID userId) {
        return mapper.selectQuestionSetProgress(userId.toString());
    }

    @Override
    public List<PracticeHistoryRow> findSubmittedHistory(UUID userId, String status, int limit) {
        return mapper.selectSubmittedHistory(
                userId.toString(),
                status,
                limit,
                MISSING_QUESTION_SET_TITLE);
    }

    @Override
    public void createSession(PracticeSessionRow session) {
        mapper.insertSession(
                session.id().toString(),
                session.userId().toString(),
                session.questionSetId() == null ? null : session.questionSetId().toString(),
                session.status().toDatabase(),
                session.totalQuestions(),
                session.startedAt(),
                session.paperId() == null ? null : session.paperId().toString(),
                session.skill(),
                session.timeLimitSeconds());
    }

    @Override
    public int submitSession(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt) {
        return mapper.markSubmitted(
                sessionId.toString(),
                userId.toString(),
                PracticeSessionStatus.IN_PROGRESS.toDatabase(),
                PracticeSessionStatus.SUBMITTED.toDatabase(),
                correctCount,
                elapsedSeconds,
                submittedAt);
    }

    @Override
    public void createAnswers(List<PracticeAnswerRow> answers) {
        for (PracticeAnswerRow answer : answers) {
            mapper.insertAnswer(
                    answer.id().toString(),
                    answer.sessionId().toString(),
                    answer.questionId().toString(),
                    answer.answerJson(),
                    answer.correct(),
                    answer.createdAt());
        }
    }
}
