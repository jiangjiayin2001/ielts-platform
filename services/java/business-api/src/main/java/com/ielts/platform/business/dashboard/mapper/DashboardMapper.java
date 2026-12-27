package com.ielts.platform.business.dashboard.mapper;

import com.ielts.platform.business.dashboard.domain.OverallAccuracyRow;
import com.ielts.platform.business.dashboard.domain.RecentSessionRow;
import com.ielts.platform.business.dashboard.domain.SkillStatRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for the learner dashboard (T38). All SQL lives in
 * {@code classpath:mappers/dashboard/DashboardMapper.xml}; cumulative statistics only count
 * sessions with {@code status = 'SUBMITTED'} and never count non-gradable answers
 * ({@code is_correct IS NULL}) in the accuracy denominator.
 */
@Mapper
public interface DashboardMapper {

    String selectUserTimezone(@Param("userId") String userId);

    int countTodayVocabReviewed(
            @Param("userId") String userId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    int countTodayQuestionsAnswered(
            @Param("userId") String userId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    int countTodayPapersStarted(
            @Param("userId") String userId,
            @Param("startUtc") Instant startUtc,
            @Param("endUtc") Instant endUtc
    );

    int countCompletedPapers(@Param("userId") String userId);

    int countSubmittedQuestions(@Param("userId") String userId);

    OverallAccuracyRow selectOverallAccuracy(@Param("userId") String userId);

    List<SkillStatRow> selectSkillStats(@Param("userId") String userId);

    List<RecentSessionRow> selectRecentSessions(
            @Param("userId") String userId,
            @Param("missingTitle") String missingTitle,
            @Param("limit") int limit
    );
}
