package com.ielts.platform.business.practice.api;

import com.ielts.platform.business.practice.dto.PaperListDataDto;
import com.ielts.platform.business.practice.dto.PaperResultDataDto;
import com.ielts.platform.business.practice.dto.PaperSessionDataDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersDataDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersRequest;
import com.ielts.platform.business.practice.dto.StartPaperSessionRequest;
import com.ielts.platform.business.practice.dto.SubmitPaperRequest;
import com.ielts.platform.business.practice.service.PaperService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student whole-paper mock exam endpoints (T30). Paper listing and starting an attempt live
 * under {@code /api/v1/papers}; every attempt read/write lives under the separate
 * {@code /api/v1/paper-sessions} prefix so no path can be ambiguous with
 * {@code /api/v1/papers/{paperId}/...}. Both prefixes are restricted to ROLE_STUDENT by
 * {@code SecurityPaths.PAPERS_PREFIX} / {@code SecurityPaths.PAPER_SESSIONS_PREFIX} and again
 * in {@link PaperService} (defense in depth).
 *
 * <p>No endpoint accepts a learner id: ownership always comes from the access token. Every
 * response is {@code Cache-Control: no-store}.
 */
@RestController
@RequestMapping("/api/v1")
public class PaperController {

    private final PaperService paperService;

    public PaperController(PaperService paperService) {
        this.paperService = paperService;
    }

    @GetMapping("/papers")
    public ResponseEntity<ApiResponse<PaperListDataDto>> listPapers() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.listPapers()));
    }

    @PostMapping("/papers/{paperId}/sessions")
    public ResponseEntity<ApiResponse<PaperSessionDataDto>> startSession(
            @PathVariable("paperId") String paperId,
            @Valid @RequestBody StartPaperSessionRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.startSession(paperId, request)));
    }

    @GetMapping("/paper-sessions/{sessionId}")
    public ResponseEntity<ApiResponse<PaperSessionDataDto>> getSession(
            @PathVariable("sessionId") String sessionId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.getSession(sessionId)));
    }

    @PutMapping("/paper-sessions/{sessionId}/answers")
    public ResponseEntity<ApiResponse<SavePaperAnswersDataDto>> saveDraftAnswers(
            @PathVariable("sessionId") String sessionId,
            @Valid @RequestBody SavePaperAnswersRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.saveDraftAnswers(sessionId, request)));
    }

    @PostMapping("/paper-sessions/{sessionId}/submit")
    public ResponseEntity<ApiResponse<PaperResultDataDto>> submitSession(
            @PathVariable("sessionId") String sessionId,
            @Valid @RequestBody(required = false) SubmitPaperRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.submitSession(sessionId, request)));
    }

    @GetMapping("/paper-sessions/{sessionId}/result")
    public ResponseEntity<ApiResponse<PaperResultDataDto>> getResult(
            @PathVariable("sessionId") String sessionId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(paperService.getResult(sessionId)));
    }
}
