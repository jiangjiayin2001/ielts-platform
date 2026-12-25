package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingReportDto;

/**
 * Strategy boundary of the writing reviewer. The current production implementation is the
 * deterministic {@link RuleBasedWritingReviewer}; replacing it with a real model only requires a
 * new implementation of this port.
 */
public interface WritingReviewProvider {

    WritingReportDto review(WritingTaskType taskType, String promptText, String essayText);
}
