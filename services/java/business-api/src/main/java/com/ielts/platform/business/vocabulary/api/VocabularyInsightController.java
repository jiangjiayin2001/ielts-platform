package com.ielts.platform.business.vocabulary.api;

import com.ielts.platform.business.vocabulary.dto.VocabularyDiagnosisDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportDataDto;
import com.ielts.platform.business.vocabulary.service.VocabularyInsightService;
import com.ielts.platform.business.web.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student vocabulary insight endpoints (V33): mistake book, weak-word diagnosis and weekly /
 * monthly learning reports. Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.VOCABULARY_PREFIX} and again in {@link VocabularyInsightService}.
 */
@RestController
@RequestMapping("/api/v1/vocabulary")
public class VocabularyInsightController {

    private final VocabularyInsightService insightService;

    public VocabularyInsightController(VocabularyInsightService insightService) {
        this.insightService = insightService;
    }

    /** 错词本：答错过且还没连续答对 2 次的词。 */
    @GetMapping("/notebook/mistakes")
    public ResponseEntity<ApiResponse<VocabularyMistakeListDataDto>> getMistakes(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(insightService.getMistakes(limit)));
    }

    /** 错词重练队列：只取错词本里的词排成学习卡。 */
    @GetMapping("/notebook/mistakes/queue")
    public ResponseEntity<ApiResponse<VocabularyMistakeQueueDataDto>> getMistakeQueue(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(insightService.getMistakeQueue(limit)));
    }

    /** 薄弱词诊断：近 30 天正确率 + 按话题（标签）聚合的薄弱项。 */
    @GetMapping("/notebook/diagnosis")
    public ResponseEntity<ApiResponse<VocabularyDiagnosisDataDto>> getDiagnosis() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(insightService.getDiagnosis()));
    }

    /** 学习周报 / 月报：period = week | month，offset = 往前翻几期（0 = 本期）。 */
    @GetMapping("/report")
    public ResponseEntity<ApiResponse<VocabularyReportDataDto>> getReport(
            @RequestParam(name = "period", required = false) String period,
            @RequestParam(name = "offset", required = false) Integer offset
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(insightService.getReport(period, offset)));
    }
}