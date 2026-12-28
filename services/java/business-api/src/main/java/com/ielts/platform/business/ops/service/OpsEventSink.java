package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.ops.domain.OpsEventDraft;

/** Sink for operations events so the request filter can be tested without persistence. */
public interface OpsEventSink {

    void record(OpsEventDraft draft);
}
