package com.ielts.platform.business.writing.worker;

import com.ielts.platform.business.writing.domain.RuleBasedWritingReviewer;
import com.ielts.platform.business.writing.domain.WritingReviewProvider;
import com.ielts.platform.business.writing.domain.WritingReviewOutcome;
import com.ielts.platform.business.writing.domain.WritingReviewRow;
import com.ielts.platform.business.writing.domain.WritingReviewStatus;
import com.ielts.platform.business.writing.domain.WritingTaskType;
import com.ielts.platform.business.writing.repository.WritingReviewRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Worker claim, retry and failure semantics (T39). */
class WritingReviewWorkerTest {

    private WritingReviewRepository repository;
    private WritingReviewProvider provider;
    private WritingReviewWorker worker;
    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        repository = mock(WritingReviewRepository.class);
        meterRegistry = new SimpleMeterRegistry();
        provider = mock(WritingReviewProvider.class);
        worker = new WritingReviewWorker(
                repository, provider, new ObjectMapper(), noOpTransactionManager(), meterRegistry);
    }

    @Test
    void claimedTaskIsProcessedAndCompletedOnlyOnce() {
        WritingReviewRow row = row(0, UUID.randomUUID());
        when(repository.claimPending(eq(row.id()), any())).thenReturn(1, 0);
        when(provider.runReview(row.taskType(), row.promptText(), row.essayText()))
                .thenReturn(new WritingReviewOutcome(
                        new RuleBasedWritingReviewer()
                                .review(row.taskType(), row.promptText(), row.essayText()),
                        "rule-based-v1"));

        worker.processOne(row);
        worker.processOne(row);

        verify(provider, times(1)).runReview(row.taskType(), row.promptText(), row.essayText());
        ArgumentCaptor<String> reportJson = ArgumentCaptor.forClass(String.class);
        verify(repository, times(1)).markCompleted(
                eq(row.id()), reportJson.capture(), eq("rule-based-v1"), eq("v1"), any());
        assertThat(reportJson.getValue()).contains("overallEstimate");
        verify(repository, never()).markRetry(any(), any(), any());
        verify(repository, never()).markFailed(any(), any(), any());
        assertThat(meterRegistry.get("writing_review_completed")
                .tag("engine", "rule-based-v1")
                .counter()
                .count()).isEqualTo(1.0d);
        assertThat(meterRegistry.get("writing_review_failed").counter().count()).isZero();
        assertThat(meterRegistry.get("writing_review_processing")
                .tag("engine", "rule-based-v1")
                .timer()
                .count()).isEqualTo(1L);
    }

    @Test
    void failedAttemptReturnsToPendingWithBackoff() {
        WritingReviewRow row = row(1, UUID.randomUUID());
        when(repository.claimPending(eq(row.id()), any())).thenReturn(1);
        when(provider.runReview(any(), any(), any()))
                .thenThrow(new IllegalStateException("boom"));

        Instant before = Instant.now();
        worker.processOne(row);
        Instant after = Instant.now();

        ArgumentCaptor<Instant> nextAttempt = ArgumentCaptor.forClass(Instant.class);
        verify(repository).markRetry(eq(row.id()), nextAttempt.capture(), any());
        assertThat(nextAttempt.getValue())
                .isAfter(before.plusSeconds(59))
                .isBefore(after.plusSeconds(61));
        verify(repository, never()).markFailed(any(), any(), any());
        verify(repository, never()).markCompleted(any(), any(), any(), any(), any());
        assertThat(meterRegistry.get("writing_review_failed").counter().count()).isEqualTo(1.0d);
    }

    @Test
    void thirdFailedAttemptMarksReviewFailedWithTruncatedMessage() {
        WritingReviewRow row = row(2, UUID.randomUUID());
        when(repository.claimPending(eq(row.id()), any())).thenReturn(1);
        when(provider.runReview(any(), any(), any()))
                .thenThrow(new IllegalStateException("x".repeat(400)));

        worker.processOne(row);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(repository).markFailed(eq(row.id()), message.capture(), any());
        assertThat(message.getValue()).hasSize(255);
        verify(repository, never()).markRetry(any(), any(), any());
        verify(repository, never()).markCompleted(any(), any(), any(), any(), any());
    }

    @Test
    void pollProcessesPendingBatchAndSkipsUnclaimedTasks() {
        WritingReviewRow first = row(0, UUID.randomUUID());
        WritingReviewRow second = row(0, UUID.randomUUID());
        when(repository.findPending(any(), eq(3))).thenReturn(List.of(first, second));
        when(repository.claimPending(eq(first.id()), any())).thenReturn(0);
        when(repository.claimPending(eq(second.id()), any())).thenReturn(1);
        when(provider.runReview(any(), any(), any()))
                .thenAnswer(invocation -> new WritingReviewOutcome(
                        new RuleBasedWritingReviewer().review(
                                WritingTaskType.TASK2, "Prompt", "word ".repeat(40)),
                        "rule-based-v1"));

        worker.pollPendingReviews();

        verify(repository).findPending(any(), eq(3));
        verify(provider, times(1)).runReview(second.taskType(), second.promptText(), second.essayText());
        verify(repository).markCompleted(
                eq(second.id()), any(), eq("rule-based-v1"), eq("v1"), any());
    }

    private static WritingReviewRow row(int attemptCount, UUID id) {
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        return new WritingReviewRow(
                id,
                UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"),
                null,
                null,
                WritingTaskType.TASK2,
                "Prompt",
                "word ".repeat(40),
                "hash",
                40,
                WritingReviewStatus.PENDING,
                attemptCount,
                createdAt,
                null,
                1,
                null,
                null,
                null,
                null,
                createdAt,
                createdAt,
                null);
    }

    private static PlatformTransactionManager noOpTransactionManager() {
        return new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
    }
}
