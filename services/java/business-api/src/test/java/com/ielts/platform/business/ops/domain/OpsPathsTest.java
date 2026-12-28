package com.ielts.platform.business.ops.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpsPathsTest {

    @Test
    @DisplayName("normalize replaces a UUID segment with {id} and keeps the other segments")
    void normalizeReplacesUuidSegment() {
        assertThat(OpsPaths.normalize(
                "/api/v1/papers/fa21fb43-c71b-4045-9372-99852e133933/READING"))
                .isEqualTo("/api/v1/papers/{id}/READING");
    }

    @Test
    @DisplayName("normalize replaces a pure numeric segment with {n}")
    void normalizeReplacesNumericSegment() {
        assertThat(OpsPaths.normalize("/api/v1/x/123")).isEqualTo("/api/v1/x/{n}");
    }

    @Test
    @DisplayName("normalize returns null for null or blank input")
    void normalizeReturnsNullForEmptyInput() {
        assertThat(OpsPaths.normalize(null)).isNull();
        assertThat(OpsPaths.normalize("")).isNull();
    }

    @Test
    @DisplayName("only business /api/v1 paths outside ops and health are monitorable")
    void isMonitorableExcludesOpsHealthAndNonApiPaths() {
        assertThat(OpsPaths.isMonitorable(
                "/api/v1/papers/fa21fb43-c71b-4045-9372-99852e133933/READING")).isTrue();
        assertThat(OpsPaths.isMonitorable("/api/v1/ops/events")).isFalse();
        assertThat(OpsPaths.isMonitorable("/api/v1/health")).isFalse();
        assertThat(OpsPaths.isMonitorable("/actuator/health")).isFalse();
        assertThat(OpsPaths.isMonitorable("/openapi/platform.yaml")).isFalse();
        assertThat(OpsPaths.isMonitorable(null)).isFalse();
    }
}
