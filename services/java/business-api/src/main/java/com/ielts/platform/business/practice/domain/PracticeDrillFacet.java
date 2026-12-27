package com.ielts.platform.business.practice.domain;

/**
 * One facet bucket returned by {@code GET /api/v1/practice/question-sets/facets}:
 * {@code value} is the filter value sent back as a query parameter, {@code label} is what the UI
 * shows and {@code count} is the number of published question sets matching that value.
 */
public record PracticeDrillFacet(
        String value,
        String label,
        int count
) {
}
