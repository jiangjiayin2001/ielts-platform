package com.ielts.platform.business.practice.dto;

import com.ielts.platform.business.practice.domain.PracticeDrillFacet;

/** Facet values for the learner drill filters: source, scene and question type. */
public record PracticeQuestionSetFacetsDto(
        java.util.List<PracticeDrillFacet> sources,
        java.util.List<PracticeDrillFacet> scenes,
        java.util.List<PracticeDrillFacet> types,
        int total
) {
    public PracticeQuestionSetFacetsDto {
        sources = sources == null ? java.util.List.of() : java.util.List.copyOf(sources);
        scenes = scenes == null ? java.util.List.of() : java.util.List.copyOf(scenes);
        types = types == null ? java.util.List.of() : java.util.List.copyOf(types);
    }
}
