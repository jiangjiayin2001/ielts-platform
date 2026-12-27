package com.ielts.platform.business.vocabulary.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** FSRS-5 core rules of T57: weights, difficulty clamping, stability growth and intervals. */
class FsrsSchedulerTest {

    private static final double DEFAULT_RETENTION = 0.9;
    private static final double GOOD_INITIAL_STABILITY = 3.173;

    @Test
    @DisplayName("NEW + GOOD enters LEARNING with initial stability W2 and a positive interval")
    void newGoodEntersLearning() {
        FsrsResult result = FsrsScheduler.schedule(
                FsrsState.initial(), FsrsRating.GOOD, 0.0, DEFAULT_RETENTION);

        assertThat(result.next().state()).isEqualTo(FsrsState.LEARNING);
        assertThat(result.next().stability()).isCloseTo(GOOD_INITIAL_STABILITY, within(1e-9));
        assertThat(result.next().reps()).isEqualTo(1);
        assertThat(result.next().lapses()).isZero();
        assertThat(result.intervalDays()).isGreaterThanOrEqualTo(1.0);
    }

    @Test
    @DisplayName("NEW + AGAIN stays in LEARNING and schedules the same day (interval 0)")
    void newAgainStaysLearningWithZeroInterval() {
        FsrsResult result = FsrsScheduler.schedule(
                FsrsState.initial(), FsrsRating.AGAIN, 0.0, DEFAULT_RETENTION);

        assertThat(result.next().state()).isEqualTo(FsrsState.LEARNING);
        assertThat(result.next().stability()).isGreaterThan(0.0);
        assertThat(result.intervalDays()).isZero();
    }

    @Test
    @DisplayName("REVIEW + GOOD with elapsed equal to the interval never decreases stability")
    void reviewGoodDoesNotDecreaseStability() {
        FsrsState review = new FsrsState(FsrsState.REVIEW, 10.0, 5.0, 2, 0);
        double interval = FsrsScheduler.schedule(
                review, FsrsRating.GOOD, 0.0, DEFAULT_RETENTION).intervalDays();

        FsrsResult result = FsrsScheduler.schedule(
                review, FsrsRating.GOOD, interval, DEFAULT_RETENTION);

        assertThat(result.next().state()).isEqualTo(FsrsState.REVIEW);
        assertThat(result.next().stability()).isGreaterThanOrEqualTo(review.stability());
        assertThat(result.next().reps()).isEqualTo(3);
    }

    @Test
    @DisplayName("EASY interval is greater than GOOD, which is greater than HARD")
    void easyGoodHardIntervalsAreOrdered() {
        FsrsState review = new FsrsState(FsrsState.REVIEW, 10.0, 5.0, 2, 0);

        double hard = FsrsScheduler.schedule(
                review, FsrsRating.HARD, 5.0, DEFAULT_RETENTION).intervalDays();
        double good = FsrsScheduler.schedule(
                review, FsrsRating.GOOD, 5.0, DEFAULT_RETENTION).intervalDays();
        double easy = FsrsScheduler.schedule(
                review, FsrsRating.EASY, 5.0, DEFAULT_RETENTION).intervalDays();

        assertThat(easy).isGreaterThan(good);
        assertThat(good).isGreaterThan(hard);
    }

    @Test
    @DisplayName("AGAIN increments lapses and lowers stability")
    void againIncrementsLapsesAndLowersStability() {
        FsrsState review = new FsrsState(FsrsState.REVIEW, 10.0, 5.0, 2, 0);

        FsrsResult result = FsrsScheduler.schedule(
                review, FsrsRating.AGAIN, 5.0, DEFAULT_RETENTION);

        assertThat(result.next().lapses()).isEqualTo(1);
        assertThat(result.next().stability()).isLessThan(review.stability());
        assertThat(result.next().state()).isEqualTo(FsrsState.RELEARNING);
        assertThat(result.intervalDays()).isZero();
    }

    @Test
    @DisplayName("difficulty stays clamped within [1, 10] after ten consecutive AGAIN ratings")
    void difficultyIsClamped() {
        FsrsState state = FsrsState.initial();
        for (int i = 0; i < 10; i++) {
            FsrsResult result = FsrsScheduler.schedule(
                    state, FsrsRating.AGAIN, 0.5, DEFAULT_RETENTION);
            state = result.next();
            assertThat(state.difficulty()).isBetween(1.0, 10.0);
        }
        assertThat(state.difficulty()).isEqualTo(10.0);
    }

    @Test
    @DisplayName("target retention changes the interval (lower retention asks for longer gaps)")
    void targetRetentionChangesInterval() {
        FsrsState review = new FsrsState(FsrsState.REVIEW, 20.0, 5.0, 2, 0);

        double lenient = FsrsScheduler.schedule(
                review, FsrsRating.GOOD, 5.0, 0.8).intervalDays();
        double strict = FsrsScheduler.schedule(
                review, FsrsRating.GOOD, 5.0, 0.9).intervalDays();

        // FSRS-5 interval = S / FACTOR * (r ^ (1 / DECAY) - 1); a lower desired retention yields
        // a longer interval. Both values must differ and follow the formula.
        assertThat(lenient).isGreaterThan(strict);
    }

    @Test
    @DisplayName("interval is clamped to [1, 36500] days for tiny and huge stability")
    void intervalIsClampedToBounds() {
        FsrsState tiny = new FsrsState(FsrsState.REVIEW, 0.0001, 5.0, 1, 0);
        FsrsState huge = new FsrsState(FsrsState.REVIEW, 1.0e9, 5.0, 1, 0);

        double minInterval = FsrsScheduler.schedule(
                tiny, FsrsRating.GOOD, 0.0, DEFAULT_RETENTION).intervalDays();
        double maxInterval = FsrsScheduler.schedule(
                huge, FsrsRating.GOOD, 0.0, DEFAULT_RETENTION).intervalDays();

        assertThat(minInterval).isEqualTo(1.0);
        assertThat(maxInterval).isEqualTo(36500.0);
    }

    @Test
    @DisplayName("state machine: NEW -> LEARNING -> REVIEW -> RELEARNING -> REVIEW")
    void stateMachineTransitions() {
        FsrsState state = FsrsState.initial();
        state = FsrsScheduler.schedule(state, FsrsRating.GOOD, 0.0, DEFAULT_RETENTION).next();
        assertThat(state.state()).isEqualTo(FsrsState.LEARNING);

        state = FsrsScheduler.schedule(state, FsrsRating.GOOD, 1.0, DEFAULT_RETENTION).next();
        assertThat(state.state()).isEqualTo(FsrsState.REVIEW);

        state = FsrsScheduler.schedule(state, FsrsRating.AGAIN, 1.0, DEFAULT_RETENTION).next();
        assertThat(state.state()).isEqualTo(FsrsState.RELEARNING);

        state = FsrsScheduler.schedule(state, FsrsRating.GOOD, 0.5, DEFAULT_RETENTION).next();
        assertThat(state.state()).isEqualTo(FsrsState.REVIEW);
    }

    @Test
    @DisplayName("invalid arguments are rejected")
    void rejectsInvalidArguments() {
        assertThatThrownBy(() -> FsrsScheduler.schedule(
                null, FsrsRating.GOOD, 0.0, DEFAULT_RETENTION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FsrsScheduler.schedule(
                FsrsState.initial(), null, 0.0, DEFAULT_RETENTION))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FsrsScheduler.schedule(
                FsrsState.initial(), FsrsRating.GOOD, 0.0, 1.0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
