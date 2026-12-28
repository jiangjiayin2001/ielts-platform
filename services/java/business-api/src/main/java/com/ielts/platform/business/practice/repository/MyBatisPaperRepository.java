package com.ielts.platform.business.practice.repository;

import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.mapper.PaperMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link PaperRepository}. All SQL lives in
 * {@code mappers/practice/PaperMapper.xml}.
 */
@Repository
public class MyBatisPaperRepository implements PaperRepository {

    private final PaperMapper mapper;

    public MyBatisPaperRepository(PaperMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<ExamPaperRow> findPapersWithParts() {
        return mapper.selectPapersWithParts();
    }

    @Override
    public List<PaperSkillSummaryRow> findSkillSummaries(List<UUID> paperIds) {
        if (paperIds.isEmpty()) {
            return List.of();
        }
        List<String> ids = paperIds.stream().map(UUID::toString).toList();
        return mapper.selectSkillSummaries(ids);
    }

    @Override
    public List<PaperSessionProgressRow> findPaperSessionProgress(UUID userId) {
        return mapper.selectPaperSessionProgress(userId.toString());
    }

    @Override
    public Optional<ExamPaperRow> findPaper(UUID paperId) {
        return Optional.ofNullable(mapper.selectPaper(paperId.toString()));
    }

    @Override
    public Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId) {
        return Optional.ofNullable(mapper.selectSession(sessionId.toString(), userId.toString()));
    }

    @Override
    public Optional<PracticeSessionRow> findInProgressSession(UUID userId, UUID paperId, String skill) {
        return Optional.ofNullable(mapper.selectInProgressSession(
                userId.toString(),
                paperId.toString(),
                skill,
                PracticeSessionStatus.IN_PROGRESS.toDatabase()));
    }

    @Override
    public List<PaperPartRow> findParts(UUID paperId, String skill) {
        return mapper.selectPaperParts(paperId.toString(), skill);
    }

    @Override
    public List<PaperQuestionRow> findQuestions(UUID paperId, String skill) {
        return mapper.selectPaperQuestions(paperId.toString(), skill);
    }

    @Override
    public Integer findMaxPartDuration(UUID paperId, String skill) {
        return mapper.selectMaxPartDuration(paperId.toString(), skill);
    }

    @Override
    public void createSession(PracticeSessionRow session) {
        mapper.insertSession(
                session.id().toString(),
                session.userId().toString(),
                session.status().toDatabase(),
                session.totalQuestions(),
                session.startedAt(),
                session.paperId().toString(),
                session.skill(),
                session.timeLimitSeconds());
    }

    @Override
    public List<PracticeAnswerRow> findAnswers(UUID sessionId) {
        return mapper.selectAnswers(sessionId.toString());
    }

    @Override
    public void upsertAnswer(UUID sessionId, UUID questionId, String answerJson, Boolean isCorrect, Instant now) {
        mapper.upsertAnswer(
                UUID.randomUUID().toString(),
                sessionId.toString(),
                questionId.toString(),
                answerJson,
                isCorrect,
                now);
    }

    @Override
    public int markSubmitted(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt) {
        return mapper.markSubmitted(
                sessionId.toString(),
                userId.toString(),
                PracticeSessionStatus.IN_PROGRESS.toDatabase(),
                PracticeSessionStatus.SUBMITTED.toDatabase(),
                correctCount,
                elapsedSeconds,
                submittedAt);
    }
}
