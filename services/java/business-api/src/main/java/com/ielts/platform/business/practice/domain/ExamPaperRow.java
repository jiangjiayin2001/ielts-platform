package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/** One exam paper row (V15 {@code exam_papers}); {@code sourceLabel} is optional free text. */
public record ExamPaperRow(
        UUID id,
        String title,
        ExamModule module,
        PaperLicenseStatus licenseStatus,
        String description,
        String sourceLabel,
        Instant createdAt
) {
}
