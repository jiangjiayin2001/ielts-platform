package com.ielts.platform.business.admin.practice.api;

import com.ielts.platform.business.admin.practice.dto.AdminPaperDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperImportResultDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPackageDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartQuestionsAddedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.BankQuestionSelectionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperPartRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperRequest;
import com.ielts.platform.business.admin.practice.dto.ExtractQuestionResultDto;
import com.ielts.platform.business.admin.practice.dto.PatchAdminPaperRequest;
import com.ielts.platform.business.admin.practice.service.AdminPaperService;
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
 * Administrator exam-paper management endpoints (T30). Access is restricted to ROLE_ADMIN by
 * {@code SecurityPaths.ADMIN_PAPERS} and again in {@link AdminPaperService}.
 */
@RestController
@RequestMapping("/api/v1/admin/papers")
public class AdminPaperController {

    private static final String PAPER_PATH = "/api/v1/admin/papers/";

    private final AdminPaperService adminPaperService;

    public AdminPaperController(AdminPaperService adminPaperService) {
        this.adminPaperService = adminPaperService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AdminPaperListDataDto>> listPapers(
            @RequestParam(name = "module", required = false) String module,
            @RequestParam(name = "skill", required = false) String skill,
            @RequestParam(name = "q", required = false) String keyword,
            @RequestParam(name = "source", required = false) String source,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size,
            HttpServletRequest httpRequest
    ) {
        AdminPaperListDataDto data = adminPaperService.listPapers(
                page, size, module, skill, keyword, source, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminPaperDataDto>> createPaper(
            @Valid @RequestBody CreateAdminPaperRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminPaperDataDto data = adminPaperService.createPaper(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, PAPER_PATH + data.paper().id())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{paperId}")
    public ResponseEntity<ApiResponse<AdminPaperDataDto>> getPaper(
            @PathVariable("paperId") String paperId,
            HttpServletRequest httpRequest
    ) {
        AdminPaperDataDto data = adminPaperService.getPaper(
                paperId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{paperId}/parts")
    public ResponseEntity<ApiResponse<AdminPaperPartCreatedDto>> addPart(
            @PathVariable("paperId") String paperId,
            @Valid @RequestBody CreateAdminPaperPartRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminPaperPartCreatedDto data = adminPaperService.addPart(
                paperId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION, PAPER_PATH + paperId)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{paperId}/parts/{partId}/questions")
    public ResponseEntity<ApiResponse<AdminQuestionCreatedDto>> addQuestion(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            @Valid @RequestBody AdminQuestionBody request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionCreatedDto data = adminPaperService.addQuestion(
                paperId, partId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.LOCATION,
                        PAPER_PATH + paperId + "/parts/" + partId + "/questions/" + data.id())
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{paperId}/parts/{partId}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionCreatedDto>> updateQuestion(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            @PathVariable("questionId") String questionId,
            @Valid @RequestBody AdminQuestionBody request,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionCreatedDto data = adminPaperService.updateQuestion(
                paperId, partId, questionId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{paperId}/parts/{partId}/questions/{questionId}")
    public ResponseEntity<ApiResponse<AdminQuestionDeletedDto>> deleteQuestion(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            @PathVariable("questionId") String questionId,
            HttpServletRequest httpRequest
    ) {
        AdminQuestionDeletedDto data = adminPaperService.deleteQuestion(
                paperId, partId, questionId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{paperId}/parts/{partId}/questions/from-bank")
    public ResponseEntity<ApiResponse<AdminPaperPartQuestionsAddedDto>> addQuestionsFromBank(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            @Valid @RequestBody BankQuestionSelectionRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminPaperPartQuestionsAddedDto data = adminPaperService.addQuestionsFromBank(
                paperId, partId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{paperId}/parts/{partId}/questions/{questionId}/extract")
    public ResponseEntity<ApiResponse<ExtractQuestionResultDto>> extractQuestion(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            @PathVariable("questionId") String questionId,
            HttpServletRequest httpRequest
    ) {
        ExtractQuestionResultDto data = adminPaperService.extractQuestion(
                paperId, partId, questionId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{paperId}/parts/{partId}")
    public ResponseEntity<ApiResponse<AdminPaperPartDeletedDto>> deletePart(
            @PathVariable("paperId") String paperId,
            @PathVariable("partId") String partId,
            HttpServletRequest httpRequest
    ) {
        AdminPaperPartDeletedDto data = adminPaperService.deletePart(
                paperId, partId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/import")
    public ResponseEntity<ApiResponse<AdminPaperImportResultDto>> importPaper(
            @RequestParam(name = "dryRun", required = false, defaultValue = "false") boolean dryRun,
            @Valid @RequestBody AdminPaperPackageDto request,
            HttpServletRequest httpRequest
    ) {
        AdminPaperImportResultDto data = adminPaperService.importPaper(
                request, dryRun, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{paperId}/export")
    public ResponseEntity<ApiResponse<AdminPaperPackageDto>> exportPaper(
            @PathVariable("paperId") String paperId,
            HttpServletRequest httpRequest
    ) {
        AdminPaperPackageDto data = adminPaperService.exportPaper(
                paperId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{paperId}")
    public ResponseEntity<ApiResponse<AdminPaperDataDto>> patchPaper(
            @PathVariable("paperId") String paperId,
            @Valid @RequestBody PatchAdminPaperRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminPaperDataDto data = adminPaperService.patchPaper(
                paperId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{paperId}")
    public ResponseEntity<ApiResponse<AdminPaperDeletedDto>> deletePaper(
            @PathVariable("paperId") String paperId,
            HttpServletRequest httpRequest
    ) {
        AdminPaperDeletedDto data = adminPaperService.deletePaper(
                paperId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
