package com.ielts.platform.business.admin.practice.api;

import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetItemDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetLibraryDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetPagedDataDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetWithQuestionsRequest;
import com.ielts.platform.business.admin.practice.dto.PatchAdminQuestionSetRequest;
import com.ielts.platform.business.admin.practice.service.AdminQuestionSetService;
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

/**
 * Administrator question-set library endpoints (T42 / T45): paged list with filters, read-only
 * detail, metadata PATCH and standalone-set DELETE. Access is restricted to ROLE_ADMIN by
 * {@code SecurityPaths.ADMIN_PREFIX} and again in {@link AdminQuestionSetService}.
 */
@RestController
@RequestMapping("/api/v1/admin/question-sets")
public class AdminQuestionSetController {

    private final AdminQuestionSetService adminQuestionSetService;

    public AdminQuestionSetController(AdminQuestionSetService adminQuestionSetService) {
        this.adminQuestionSetService = adminQuestionSetService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AdminQuestionSetPagedDataDto>> listQuestionSets(
            @RequestParam(name = "skill", required = false) String skill,
            @RequestParam(name = "paperId", required = false) String paperId,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "published", required = false) Boolean published,
            @RequestParam(name = "limit", required = false) Integer limit,
            @RequestParam(name = "page", required = false) Integer page
    ) {
        AdminQuestionSetPagedDataDto data = adminQuestionSetService.listQuestionSets(
                limit, page, skill, paperId, keyword, published);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminQuestionSetLibraryDetailDto>> getQuestionSetDetail(
            @PathVariable("id") String questionSetId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetLibraryDetailDto data = adminQuestionSetService.getQuestionSetDetail(
                questionSetId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminQuestionSetLibraryDetailDto>> createQuestionSet(
            @Valid @RequestBody CreateQuestionSetWithQuestionsRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetLibraryDetailDto data = adminQuestionSetService.createQuestionSet(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, "/api/v1/admin/question-sets/" + data.id())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{id}/questions")
    public ResponseEntity<ApiResponse<AdminQuestionListDataDto>> listQuestions(
            @PathVariable("id") String questionSetId
    ) {
        AdminQuestionListDataDto data = adminQuestionSetService.listQuestions(questionSetId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{id}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionCreatedDto>> getQuestion(
            @PathVariable("id") String questionSetId,
            @PathVariable("questionId") String questionId
    ) {
        AdminQuestionCreatedDto data = adminQuestionSetService.getQuestion(questionSetId, questionId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{id}/questions")
    public ResponseEntity<ApiResponse<AdminQuestionCreatedDto>> addQuestion(
            @PathVariable("id") String questionSetId,
            @Valid @RequestBody AdminQuestionBody request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionCreatedDto data = adminQuestionSetService.addQuestion(
                questionSetId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION,
                        "/api/v1/admin/question-sets/" + questionSetId + "/questions/" + data.id())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{id}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionCreatedDto>> updateQuestion(
            @PathVariable("id") String questionSetId,
            @PathVariable("questionId") String questionId,
            @Valid @RequestBody AdminQuestionBody request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionCreatedDto data = adminQuestionSetService.updateQuestion(
                questionSetId, questionId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{id}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionDeletedDto>> deleteQuestion(
            @PathVariable("id") String questionSetId,
            @PathVariable("questionId") String questionId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionDeletedDto data = adminQuestionSetService.deleteQuestion(
                questionSetId, questionId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminQuestionSetItemDto>> updateQuestionSet(
            @PathVariable("id") String questionSetId,
            @Valid @RequestBody PatchAdminQuestionSetRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetItemDto data = adminQuestionSetService.updateQuestionSet(
                questionSetId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<AdminQuestionSetDeletedDto>> deleteQuestionSet(
            @PathVariable("id") String questionSetId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionSetDeletedDto data = adminQuestionSetService.deleteQuestionSet(
                questionSetId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
