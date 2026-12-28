package com.ielts.platform.business.admin.dto;

/** Frozen {@code StudentData} schema (the {@code data} object of StudentEnvelope). */
public record StudentDataDto(
        StudentDetailDto student
) {
}
