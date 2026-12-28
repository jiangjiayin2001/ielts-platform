package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;

/**
 * 学习计划的唯一校验与合并规则。
 *
 * <p>词书选择页和旧的学习设置入口都会改计划，如果两边各写一套校验，迟早会出现「这个入口能存
 * 5 个新词、那个入口报错」的分裂。这里集中定义：
 * <ul>
 *   <li>{@code newPerDay} 5–200；{@code reviewPerDay} 20–1000（两道独立配额）；</li>
 *   <li>{@code targetRetention} 只接受 0.8 / 0.85 / 0.9 / 0.95；</li>
 *   <li>{@code studyScope} 只接受 ALL / UNLEARNED / FAVORITES；</li>
 *   <li>请求里没传的字段沿用原值，不会把学员已经设好的偏好重置。</li>
 * </ul>
 */
final class VocabularyPlanRules {

    static final int MIN_NEW_PER_DAY = 5;
    static final int MAX_NEW_PER_DAY = 200;
    static final int MIN_REVIEW_PER_DAY = 20;
    static final int MAX_REVIEW_PER_DAY = 1000;
    private static final double[] ALLOWED_RETENTIONS = {0.8, 0.85, 0.9, 0.95};

    private VocabularyPlanRules() {
    }

    /** 把请求合并到已有计划上，返回可直接落库的行。 */
    static VocabularySettingsRow merge(
            UUID userId, VocabularySettingsRow existing, VocabularySettingsRequest request) {
        if (request == null) {
            throw VocabularyException.planInvalid("plan", "Request body is required.");
        }
        int newPerDay = existing.newPerDay();
        if (request.newPerDay() != null) {
            if (request.newPerDay() < MIN_NEW_PER_DAY || request.newPerDay() > MAX_NEW_PER_DAY) {
                throw VocabularyException.planInvalid("newPerDay", "Must be between 5 and 200.");
            }
            newPerDay = request.newPerDay();
        }
        int reviewPerDay = existing.reviewPerDay();
        if (request.reviewPerDay() != null) {
            if (request.reviewPerDay() < MIN_REVIEW_PER_DAY
                    || request.reviewPerDay() > MAX_REVIEW_PER_DAY) {
                throw VocabularyException.planInvalid(
                        "reviewPerDay", "Must be between 20 and 1000.");
            }
            reviewPerDay = request.reviewPerDay();
        }
        double retention = existing.targetRetention();
        if (request.targetRetention() != null) {
            if (!isAllowedRetention(request.targetRetention())) {
                throw VocabularyException.planInvalid(
                        "targetRetention", "Must be one of 0.8, 0.85, 0.9 or 0.95.");
            }
            retention = request.targetRetention();
        }
        boolean listen = request.listenEnabled() != null
                ? request.listenEnabled() : existing.listenEnabled();
        boolean spelling = request.spellingEnabled() != null
                ? request.spellingEnabled() : existing.spellingEnabled();
        String scope = request.studyScope() != null
                ? normalizeScope(request.studyScope()) : existing.studyScope();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return new VocabularySettingsRow(
                userId,
                existing.bookId(),
                newPerDay,
                reviewPerDay,
                retention,
                listen,
                spelling,
                scope,
                existing.active(),
                existing.selectedAt() == null ? now : existing.selectedAt(),
                existing.createdAt() == null ? now : existing.createdAt(),
                now);
    }

    /** 新选一本书时的默认计划。 */
    static VocabularySettingsRow defaultPlan(UUID userId, UUID bookId, Instant now) {
        return new VocabularySettingsRow(
                userId,
                bookId,
                VocabularySettingsRow.DEFAULT_NEW_PER_DAY,
                VocabularySettingsRow.DEFAULT_REVIEW_PER_DAY,
                VocabularySettingsRow.DEFAULT_TARGET_RETENTION,
                VocabularySettingsRow.DEFAULT_LISTEN_ENABLED,
                VocabularySettingsRow.DEFAULT_SPELLING_ENABLED,
                VocabularySettingsRow.DEFAULT_STUDY_SCOPE,
                false,
                now,
                now,
                now);
    }

    static String normalizeScope(String raw) {
        String value = raw == null ? null : raw.strip().toUpperCase(Locale.ROOT);
        if (VocabularySettingsRow.SCOPE_ALL.equals(value)
                || VocabularySettingsRow.SCOPE_UNLEARNED.equals(value)
                || VocabularySettingsRow.SCOPE_FAVORITES.equals(value)) {
            return value;
        }
        throw VocabularyException.planInvalid(
                "studyScope", "Must be one of ALL, UNLEARNED or FAVORITES.");
    }

    static boolean isAllowedRetention(double value) {
        for (double allowed : ALLOWED_RETENTIONS) {
            if (Math.abs(allowed - value) < 1e-9) {
                return true;
            }
        }
        return false;
    }
}
