package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsEventInsertRow;

/** Append-only persistence boundary for operations events. */
public interface OpsEventRepository {

    void append(OpsEventInsertRow row);
}
