package com.ielts.platform.business.goals.mapper;

import com.ielts.platform.business.goals.domain.LearningGoalsRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * Native MyBatis mapper for {@code learning_goals} (ADR 0007: no MyBatis-Plus). SQL lives in
 * {@code classpath:mappers/goals/GoalsMapper.xml} with enumerated columns and bound parameters.
 */
@Mapper
public interface GoalsMapper {

    LearningGoalsRow selectGoals(@Param("userId") String userId);

    int upsertGoals(
            @Param("userId") String userId,
            @Param("targetOverall") java.math.BigDecimal targetOverall,
            @Param("targetListening") java.math.BigDecimal targetListening,
            @Param("targetReading") java.math.BigDecimal targetReading,
            @Param("targetWriting") java.math.BigDecimal targetWriting,
            @Param("targetSpeaking") java.math.BigDecimal targetSpeaking,
            @Param("examDate") java.time.LocalDate examDate,
            @Param("dailyMinutes") Integer dailyMinutes,
            @Param("createdAt") java.time.Instant createdAt,
            @Param("updatedAt") java.time.Instant updatedAt
    );

    String selectUserTimezone(@Param("userId") String userId);
}
