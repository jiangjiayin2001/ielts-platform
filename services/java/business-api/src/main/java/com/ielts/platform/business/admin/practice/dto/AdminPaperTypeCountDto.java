package com.ielts.platform.business.admin.practice.dto;

/** Count of one question type inside a paper part (type distribution). */
public record AdminPaperTypeCountDto(
        String type,
        int count
) {
}
