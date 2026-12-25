package com.ielts.platform.business.admin.vocabulary.dto;

/** Administrator view of one vocabulary tag. */
public record AdminTagDto(String tagId, String name, int wordCount, boolean builtIn) {
}
