package com.ielts.platform.business.admin.practice.api;

import com.ielts.platform.business.admin.practice.dto.AdminPaperDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartCreatedDto;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperPartRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperRequest;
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
