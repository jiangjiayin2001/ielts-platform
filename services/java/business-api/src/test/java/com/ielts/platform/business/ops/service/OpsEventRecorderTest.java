package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.ops.domain.OpsEventDraft;
import com.ielts.platform.business.ops.domain.OpsEventInsertRow;
import com.ielts.platform.business.ops.domain.OpsEventLevel;
import com.ielts.platform.business.ops.domain.OpsEventType;
import com.ielts.platform.business.ops.repository.OpsEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Recorder rules of T50: null safety, row mapping, truncation and swallow-on-failure. */
class OpsEventRecorderTest {

    private static final UUID USER_ID = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");

    private OpsEventRepository repository;
    private OpsEventRecorder recorder;

    @BeforeEach
    void setUp() {
        repository = mock(OpsEventRepository.class);
        // Runs the submitted task on the calling thread, so assertions need no waiting.
        recorder = new OpsEventRecorder(repository, Runnable::run);
    }

    @Test
    @DisplayName("record ignores a null draft and never touches the repository")
    void recordIgnoresNullDraft() {
        recorder.record(null);

        verify(repository, never()).append(any());
    }

    @Test
    @DisplayName("record maps the draft to one row with a generated id and UTC timestamp")
    void recordPersistsGeneratedRow() {
        recorder.record(draft("GET /api/v1/papers 200 12ms", "{\"statusFamily\":\"2xx\"}"));

        ArgumentCaptor<OpsEventInsertRow> captor = ArgumentCaptor.forClass(OpsEventInsertRow.class);
        verify(repository).append(captor.capture());
        OpsEventInsertRow row = captor.getValue();
        assertThat(row.id()).isNotBlank();
        assertThat(row.createdAt()).isNotNull();
        assertThat(row.eventType()).isEqualTo("HTTP_REQUEST");
        assertThat(row.level()).isEqualTo("INFO");
        assertThat(row.source()).isEqualTo("business-api");
        assertThat(row.actorUserId()).isEqualTo(USER_ID.toString());
        assertThat(row.actorRole()).isEqualTo("OPS");
        assertThat(row.httpMethod()).isEqualTo("GET");
        assertThat(row.httpPath()).isEqualTo("/api/v1/papers");
        assertThat(row.httpStatus()).isEqualTo(200);
        assertThat(row.durationMs()).isEqualTo(12);
        assertThat(row.message()).isEqualTo("GET /api/v1/papers 200 12ms");
        assertThat(row.detailJson()).isEqualTo("{\"statusFamily\":\"2xx\"}");
    }

    @Test
    @DisplayName("a failing repository insert is swallowed so it never breaks the request")
    void repositoryFailureDoesNotPropagate() {
        doThrow(new IllegalStateException("database down")).when(repository).append(any());

        assertThatCode(() -> recorder.record(draft("GET /api/v1/papers 200 12ms", "{}")))
                .doesNotThrowAnyException();
        verify(repository).append(any());
    }

    @Test
    @DisplayName("messages longer than 500 characters are truncated before persistence")
    void truncatesOverlongMessage() {
        String longMessage = "x".repeat(600);

        recorder.record(draft(longMessage, "{}"));

        ArgumentCaptor<OpsEventInsertRow> captor = ArgumentCaptor.forClass(OpsEventInsertRow.class);
        verify(repository).append(captor.capture());
        assertThat(captor.getValue().message()).isEqualTo("x".repeat(500));
    }

    private static OpsEventDraft draft(String message, String detailJson) {
        return new OpsEventDraft(
                OpsEventType.HTTP_REQUEST,
                OpsEventLevel.INFO,
                "business-api",
                USER_ID,
                "OPS",
                "GET",
                "/api/v1/papers",
                200,
                12,
                "0123456789abcdef0123456789abcdef",
                "127.0.0.1",
                message,
                detailJson);
    }
}
