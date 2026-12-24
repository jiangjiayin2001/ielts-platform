package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.practice.domain.PracticeSkill;

import java.util.List;

/**
 * Practice-only band estimate for LISTENING / READING attempts.
 *
 * <p>Conversion tables follow the widely published typical raw-score (out of 40) to IELTS band
 * reference ranges. They are <strong>for practice reference only and are not an official IELTS
 * conversion</strong>; shorter papers are scaled proportionally to 40 questions before lookup.
 * WRITING / SPEAKING return {@code null} because they are not auto-graded.
 */
public final class EstimatedBandTable {

    private static final int FULL_PAPER_QUESTIONS = 40;

    private record BandCutoff(int minRaw, double band) {
    }

    // Academic Reading (raw out of 40 -> band), descending thresholds.
    private static final List<BandCutoff> ACADEMIC_READING = List.of(
            new BandCutoff(39, 9.0),
            new BandCutoff(37, 8.5),
            new BandCutoff(35, 8.0),
            new BandCutoff(33, 7.5),
            new BandCutoff(30, 7.0),
            new BandCutoff(27, 6.5),
            new BandCutoff(23, 6.0),
            new BandCutoff(20, 5.5),
            new BandCutoff(15, 5.0),
            new BandCutoff(13, 4.5),
            new BandCutoff(10, 4.0),
            new BandCutoff(8, 3.5),
            new BandCutoff(6, 3.0),
            new BandCutoff(4, 2.5),
            new BandCutoff(3, 2.0),
            new BandCutoff(2, 1.5),
            new BandCutoff(1, 1.0),
            new BandCutoff(0, 0.0));

    // Listening (raw out of 40 -> band), descending thresholds.
    private static final List<BandCutoff> LISTENING = List.of(
            new BandCutoff(39, 9.0),
            new BandCutoff(37, 8.5),
            new BandCutoff(35, 8.0),
            new BandCutoff(32, 7.5),
            new BandCutoff(30, 7.0),
            new BandCutoff(26, 6.5),
            new BandCutoff(23, 6.0),
            new BandCutoff(20, 5.5),
            new BandCutoff(16, 5.0),
            new BandCutoff(13, 4.5),
            new BandCutoff(10, 4.0),
            new BandCutoff(8, 3.5),
            new BandCutoff(6, 3.0),
            new BandCutoff(4, 2.5),
            new BandCutoff(3, 2.0),
            new BandCutoff(2, 1.5),
            new BandCutoff(1, 1.0),
            new BandCutoff(0, 0.0));

    private EstimatedBandTable() {
    }

    /**
     * Estimates a band for one attempt. Returns {@code null} for WRITING / SPEAKING or when there
     * is no auto-gradable question to divide by.
     */
    public static Double estimate(PracticeSkill skill, int correctCount, int gradableCount) {
        if (skill == null || gradableCount <= 0) {
            return null;
        }
        List<BandCutoff> table = switch (skill) {
            case READING -> ACADEMIC_READING;
            case LISTENING -> LISTENING;
            case WRITING, SPEAKING -> null;
        };
        if (table == null) {
            return null;
        }
        int scaled = (int) Math.round(correctCount * (double) FULL_PAPER_QUESTIONS / gradableCount);
        int clamped = Math.clamp(scaled, 0, FULL_PAPER_QUESTIONS);
        for (BandCutoff cutoff : table) {
            if (clamped >= cutoff.minRaw()) {
                return cutoff.band();
            }
        }
        return 0.0;
    }
}
