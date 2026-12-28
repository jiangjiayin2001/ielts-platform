package com.ielts.platform.business.writing.worker;

import com.ielts.platform.business.writing.domain.WritingReviewProvider;
import com.ielts.platform.business.writing.domain.WritingReviewOutcome;
import com.ielts.platform.business.writing.domain.WritingReviewRow;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import com.ielts.platform.business.writing.repository.WritingReviewRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Asynchronous writing-review worker (T39).
 *
 * <p>Every two seconds it picks at most {@value #MAX_BATCH_SIZE} PENDING reviews whose backoff
 * time has elapsed and claims each one with a conditional UPDATE ({@code WHERE status='PENDING'}).
 * A claim that affects zero rows means another instance won the race, so the task is skipped.
 * The provider runs outside any transaction; only the short claim and result/failure state
 * transitions go through {@link TransactionTemplate}, never a long transaction around the
 * analysis. A failed attempt returns to PENDING with a backoff of {@code 30s * attempt_count};
 * the third failed attempt marks the review FAILED with a truncated error message.
 */
@Component
@ConditionalOnProperty(name = "app.writing.worker.enabled", havingValue = "true", matchIfMissing = true)
public class WritingReviewWorker {
    public static final String RUBRIC_VERSION = "v1";
    static final int MAX_BATCH_SIZE = 3;
    static final int MAX_ATTEMPTS = 3;
    private static final Duration BACKOFF_STEP = Duration.ofSeconds(30);
    private static final int MAX_ERROR_LENGTH = 255;

    private static final Logger LOGGER = LoggerFactory.getLogger(WritingReviewWorker.class);

    private final WritingReviewRepository repository;
    private final WritingReviewProvider provider;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final MeterRegistry meterRegistry;
    private final Counter failedCounter;

    public WritingReviewWorker(
            WritingReviewRepository repository,
            WritingReviewProvider provider,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager,
            MeterRegistry meterRegistry
    ) {
        this.repository = repository;
        this.provider = provider;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.meterRegistry = meterRegistry;
        this.failedCounter = Counter.builder("writing_review_failed")
                .description("Writing review attempts that failed (retried or marked FAILED)")
                .register(meterRegistry);
    }

    /** Scheduler entry point; reads candidates outside any transaction. */
    @Scheduled(fixedDelay = 2000)
    public void pollPendingReviews() {
        List<WritingReviewRow> pending = repository.findPending(now(), MAX_BATCH_SIZE);
        for (WritingReviewRow row : pending) {
            processOne(row);
        }
    }

    /**
     * Claims one task in a short transaction, runs the provider outside any transaction and
     * records the outcome in another short transaction.
     */
    void processOne(WritingReviewRow row) {
        Boolean claimed = transactionTemplate.execute(
                status -> repository.claimPending(row.id(), now()) == 1);
        if (!Boolean.TRUE.equals(claimed)) {
            return;
        }
        int attempt = row.attemptCount() + 1;
        long startedAt = System.nanoTime();
        try {
            WritingReviewOutcome outcome = provider.runReview(
                    row.taskType(), row.promptText(), row.essayText());
            WritingReportDto report = outcome.report();
            if (report == null) {
                throw new IllegalStateException("Review provider returned no report.");
            }
            String reportJson = objectMapper.writeValueAsString(report);
            Instant completedAt = now();
            transactionTemplate.executeWithoutResult(status -> repository.markCompleted(
                    row.id(), reportJson, outcome.modelId(), RUBRIC_VERSION, completedAt));
            completedCounter(outcome.modelId()).increment();
            processingTimer(outcome.modelId()).record(Duration.ofNanos(System.nanoTime() - startedAt));
        } catch (RuntimeException ex) {
            failedCounter.increment();
            handleFailure(row, attempt, ex);
        }
    }

    /**
     * Completed reviews by the engine that actually produced them, so "how much of the traffic is
     * served by the AI service vs the rule fallback" is answerable from metrics instead of logs.
     */
    private Counter completedCounter(String modelId) {
        return Counter.builder("writing_review_completed")
                .description("Writing reviews completed, tagged by producing engine")
                .tag("engine", modelId)
                .register(meterRegistry);
    }

    private Timer processingTimer(String modelId) {
        return Timer.builder("writing_review_processing")
                .description("Time from claim to report persisted")
                .tag("engine", modelId)
                .register(meterRegistry);
    }

    private void handleFailure(WritingReviewRow row, int attempt, RuntimeException error) {
        Instant failedAt = now();
        String message = truncateError(error);
        LOGGER.warn("writing_review_attempt_failed reviewId={} attempt={} reason={}",
                row.id(), attempt, message);
        transactionTemplate.executeWithoutResult(status -> {
            if (attempt >= MAX_ATTEMPTS) {
                repository.markFailed(row.id(), message, failedAt);
            } else {
                Instant nextAttemptAt = failedAt.plus(BACKOFF_STEP.multipliedBy(attempt));
                repository.markRetry(row.id(), nextAttemptAt, failedAt);
            }
        });
    }

    private static String truncateError(RuntimeException error) {
        String raw = error.getMessage();
        if (raw == null || raw.isBlank()) {
            raw = error.getClass().getSimpleName();
        }
        String trimmed = raw.strip();
        return trimmed.length() <= MAX_ERROR_LENGTH
                ? trimmed
                : trimmed.substring(0, MAX_ERROR_LENGTH);
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
