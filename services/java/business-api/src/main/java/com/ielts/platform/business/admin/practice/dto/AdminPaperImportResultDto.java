package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

/**
 * Response of {@code POST /api/v1/admin/papers/import} (T58). Dry-run responses carry
 * {@code valid/errors/warnings/summary}; committed imports carry {@code paperId/parts/questions}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AdminPaperImportResultDto(
        String paperId,
        Integer parts,
        Integer questions,
        Boolean valid,
        List<String> errors,
        List<String> warnings,
        Summary summary
) {
    public static AdminPaperImportResultDto dryRun(
            boolean valid,
            List<String> errors,
            List<String> warnings,
            Summary summary
    ) {
        return new AdminPaperImportResultDto(
                null, null, null, valid,
                errors == null ? List.of() : List.copyOf(errors),
                warnings == null ? List.of() : List.copyOf(warnings),
                summary);
    }

    public static AdminPaperImportResultDto imported(String paperId, int parts, int questions) {
        return new AdminPaperImportResultDto(paperId, parts, questions, null, null, null, null);
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Summary(
            int parts,
            int questions,
            Map<String, Integer> bySkill,
            Map<String, Integer> byType
    ) {
    }
}
