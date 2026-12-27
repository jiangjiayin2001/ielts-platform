package com.ielts.platform.business.practice.api;

import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.dto.PracticeQuestionSetFacetsDto;
import com.ielts.platform.business.practice.dto.PracticeResultDataDto;
import com.ielts.platform.business.practice.dto.PracticeSessionDataDto;
import com.ielts.platform.business.practice.dto.QuestionSetListDataDto;
import com.ielts.platform.business.practice.dto.StartPracticeRequest;
import com.ielts.platform.business.practice.dto.SubmitPracticeRequest;
import com.ielts.platform.business.practice.service.PracticeService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student practice endpoints (M1-2). Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.PRACTICE_PREFIX} and again in {@link PracticeService} (defense in depth).
 *
 * <p>No endpoint accepts a learner id: ownership always comes from the access token. There is no
 * DELETE and no endpoint that edits a submitted attempt.
 */
@RestController
@RequestMapping("/api/v1/practice")
public class PracticeController {

    private final PracticeService practiceService;

    public PracticeController(PracticeService practiceService) {
        this.practiceService = practiceService;
    }

    @GetMapping("/question-sets")
    public ResponseEntity<ApiResponse<QuestionSetListDataDto>> listQuestionSets(
            @RequestParam(name = "skill", required = false) String skill,
            @RequestParam(name = "paperId", required = false) String paperId,
            @RequestParam(name = "sourceLabel", required = false) String sourceLabel,
            @RequestParam(name = "questionType", required = false) String questionType,
            @RequestParam(name = "scene", required = false) String scene,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.listQuestionSets(
                        skill, paperId, sourceLabel, questionType, scene, status, limit)));
    }

    @GetMapping("/question-sets/facets")
    public ResponseEntity<ApiResponse<PracticeQuestionSetFacetsDto>> getQuestionSetFacets(
            @RequestParam(name = "skill", required = false) String skill
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.getQuestionSetFacets(skill)));
    }

    @GetMapping("/history")
    public ResponseEntity<ApiResponse<PracticeHistoryDataDto>> getHistory(
            @RequestParam(name = "limit", required = false) String limit
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.getHistory(limit)));
    }

    @PostMapping("/sessions")
    public ResponseEntity<ApiResponse<PracticeSessionDataDto>> startSession(
            @Valid @RequestBody StartPracticeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.startSession(request)));
    }

    @GetMapping("/sessions/{sessionId}")
    public ResponseEntity<ApiResponse<PracticeSessionDataDto>> getSession(
            @PathVariable("sessionId") String sessionId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.getSession(sessionId)));
    }

    @GetMapping("/sessions/{sessionId}/result")
    public ResponseEntity<ApiResponse<PracticeResultDataDto>> getResult(
            @PathVariable("sessionId") String sessionId
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.getResult(sessionId)));
    }

    @PostMapping("/sessions/{sessionId}/submit")
    public ResponseEntity<ApiResponse<PracticeResultDataDto>> submitSession(
            @PathVariable("sessionId") String sessionId,
            @Valid @RequestBody SubmitPracticeRequest request
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(practiceService.submitSession(sessionId, request)));
    }
}
