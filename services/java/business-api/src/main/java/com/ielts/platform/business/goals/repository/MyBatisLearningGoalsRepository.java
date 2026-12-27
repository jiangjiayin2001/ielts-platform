package com.ielts.platform.business.goals.repository;

import com.ielts.platform.business.goals.domain.LearningGoalsRow;
import com.ielts.platform.business.goals.mapper.GoalsMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link LearningGoalsRepository}; SQL lives in
 * {@code mappers/goals/GoalsMapper.xml}.
 */
@Repository
public class MyBatisLearningGoalsRepository implements LearningGoalsRepository {

    private final GoalsMapper mapper;

    public MyBatisLearningGoalsRepository(GoalsMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<LearningGoalsRow> findGoals(UUID userId) {
        return Optional.ofNullable(mapper.selectGoals(userId.toString()));
    }

    @Override
    public void upsertGoals(LearningGoalsRow goals) {
        mapper.upsertGoals(
                goals.userId().toString(),
                goals.targetOverall(),
                goals.targetListening(),
                goals.targetReading(),
                goals.targetWriting(),
                goals.targetSpeaking(),
                goals.examDate(),
                goals.dailyMinutes(),
                goals.createdAt(),
                goals.updatedAt());
    }

    @Override
    public String findUserTimezone(UUID userId) {
        return mapper.selectUserTimezone(userId.toString());
    }
}
