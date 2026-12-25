package com.ielts.platform.business.admin.practice.repository;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
import com.ielts.platform.business.admin.practice.mapper.AdminQuestionSetMapper;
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
}
