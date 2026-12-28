package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.ops.domain.OpsEventDraft;
import com.ielts.platform.business.ops.domain.OpsEventInsertRow;
import com.ielts.platform.business.ops.repository.OpsEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

/**
 * Asynchronously persists operations events.
 *
 * <p>Monitoring must never slow down or break a business request: submission is off-loaded to
 * the bounded {@code opsEventExecutor}, a rejected submission only logs one warning, and any
 * persistence failure is swallowed after logging.
 */
@Component
public class OpsEventRecorder implements OpsEventSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpsEventRecorder.class);
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final int MAX_DETAIL_JSON_LENGTH = 4000;

    private final OpsEventRepository repository;
    private final TaskExecutor executor;

    public OpsEventRecorder(
            OpsEventRepository repository,
            @Qualifier("opsEventExecutor") TaskExecutor executor
    ) {
        this.repository = repository;
        this.executor = executor;
    }

    @Override
    public void record(OpsEventDraft draft) {
        if (draft == null) {
            return;
        }
        try {
            executor.execute(() -> append(draft));
        } catch (RejectedExecutionException ex) {
            LOGGER.warn("ops_event_rejected type={} path={}", draft.type(), draft.httpPath());
        }
    }

    private void append(OpsEventDraft draft) {
        try {
            OpsEventInsertRow row = new OpsEventInsertRow(
                    UUID.randomUUID().toString(),
                    draft.type() == null ? null : draft.type().name(),
                    draft.level() == null ? null : draft.level().name(),
                    draft.source(),
                    draft.actorUserId() == null ? null : draft.actorUserId().toString(),
                    draft.actorRole(),
                    draft.httpMethod(),
                    draft.httpPath(),
                    draft.httpStatus(),
                    draft.durationMs(),
                    draft.traceId(),
                    draft.clientIp(),
                    truncate(draft.message(), MAX_MESSAGE_LENGTH),
                    truncate(draft.detailJson(), MAX_DETAIL_JSON_LENGTH),
                    LocalDateTime.now(ZoneOffset.UTC));
            repository.append(row);
        } catch (RuntimeException ex) {
            LOGGER.warn("ops_event_append_failed type={} path={}", draft.type(), draft.httpPath());
        }
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
