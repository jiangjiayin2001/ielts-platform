package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.ops.dto.OpsDependencyDto;

/**
 * Outbound dependency probe used by the system snapshot. Production implementation is
 * {@link HttpAiServiceProbe}; tests replace it with a stub so no network is required.
 */
public interface OpsAiProbe {

    OpsDependencyDto probe();
}
