package com.ielts.platform.business.admin.practice.api;

import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetListDataDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetRequest;
import com.ielts.platform.business.admin.practice.dto.PatchQuestionRequest;
import com.ielts.platform.business.admin.practice.service.AdminPracticeService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Administrator question-bank management endpoints (question-set read/create, question
 * append/edit/delete). Access is restricted to ROLE_ADMIN by
 * {@code SecurityPaths.ADMIN_PRACTICE} and again in {@link AdminPracticeService}.
 */
@RestController
@RequestMapping("/api/v1/admin/practice")
public class AdminPracticeController {

    private static final String QUESTION_SET_PATH = "/api/v1/admin/practice/question-sets/";

    private final AdminPracticeService adminPracticeService;

    public AdminPracticeController(AdminPracticeService adminPracticeService) {
        this.adminPracticeService = adminPracticeService;
    }

    @GetMapping("/question-sets")
    public ResponseEntity<ApiResponse<AdminQuestionSetListDataDto>> listQuestionSets(
            @RequestParam(name = "limit", required = false) Integer limit,
            @RequestParam(name = "keyword", required = false) String keyword,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetListDataDto data = adminPracticeService.listQuestionSets(
                limit, keyword, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/question-sets")
    public ResponseEntity<ApiResponse<AdminQuestionSetDataDto>> createQuestionSet(
            @Valid @RequestBody CreateQuestionSetRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetDataDto data = adminPracticeService.createQuestionSet(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, QUESTION_SET_PATH + data.questionSet().id())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/question-sets/{questionSetId}")
    public ResponseEntity<ApiResponse<AdminQuestionSetDataDto>> getQuestionSet(
            @PathVariable("questionSetId") String questionSetId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetDataDto data = adminPracticeService.getQuestionSet(
                questionSetId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/question-sets/{questionSetId}/questions")
    public ResponseEntity<ApiResponse<AdminQuestionDto>> appendQuestion(
            @PathVariable("questionSetId") String questionSetId,
            @Valid @RequestBody CreateQuestionRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionDto data = adminPracticeService.appendQuestion(
                questionSetId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(QUESTION_SET_PATH + questionSetId))
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/question-sets/{questionSetId}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionDto>> updateQuestion(
            @PathVariable("questionSetId") String questionSetId,
            @PathVariable("questionId") String questionId,
            @Valid @RequestBody PatchQuestionRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionDto data = adminPracticeService.updateQuestion(
                questionSetId, questionId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/question-sets/{questionSetId}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionDeletedDto>> deleteQuestion(
            @PathVariable("questionSetId") String questionSetId,
            @PathVariable("questionId") String questionId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionDeletedDto data = adminPracticeService.deleteQuestion(
                questionSetId, questionId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
