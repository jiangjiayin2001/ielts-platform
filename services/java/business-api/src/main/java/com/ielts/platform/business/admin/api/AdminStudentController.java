package com.ielts.platform.business.admin.api;

import com.ielts.platform.business.admin.dto.StudentDataDto;
import com.ielts.platform.business.admin.dto.StudentListDataDto;
import com.ielts.platform.business.admin.dto.StudentStatusUpdateRequest;
import com.ielts.platform.business.admin.service.AdminStudentService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Frozen administrator student management endpoints (T11 / D17). Access is restricted to
 * ROLE_ADMIN by {@code SecurityPaths.ADMIN_PREFIX} and again in the service layer.
 *
 * <p>Deliberately no DELETE endpoint and no role-changing endpoint.
 */
@RestController
@RequestMapping("/api/v1/admin/students")
public class AdminStudentController {

    private static final MediaType TEXT_CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final AdminStudentService adminStudentService;

    public AdminStudentController(AdminStudentService adminStudentService) {
        this.adminStudentService = adminStudentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<StudentListDataDto>> listStudents(
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size,
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "sort", required = false) String sort,
            HttpServletRequest httpRequest
    ) {
        StudentListDataDto data = adminStudentService.listStudents(
                page, size, query, status, sort, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{studentId}")
    public ResponseEntity<ApiResponse<StudentDataDto>> getStudent(
            @PathVariable("studentId") String studentId,
            HttpServletRequest httpRequest
    ) {
        StudentDataDto data = adminStudentService.getStudent(studentId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{studentId}/practice-history")
    public ResponseEntity<ApiResponse<PracticeHistoryDataDto>> getStudentPracticeHistory(
            @PathVariable("studentId") String studentId,
            HttpServletRequest httpRequest
    ) {
        PracticeHistoryDataDto data = adminStudentService.getStudentPracticeHistory(
                studentId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{studentId}/status")
    public ResponseEntity<ApiResponse<StudentDataDto>> updateStudentStatus(
            @PathVariable("studentId") String studentId,
            @Valid @RequestBody StudentStatusUpdateRequest request,
            HttpServletRequest httpRequest
    ) {
        StudentDataDto data = adminStudentService.updateStatus(
                studentId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportStudents(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "status", required = false) String status,
            HttpServletRequest httpRequest
    ) {
        AdminStudentService.ExportFile export = adminStudentService.exportStudents(
                query, status, ClientAddress.resolve(httpRequest));
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(export.filename())
                .build();
        return ResponseEntity.ok()
                .contentType(TEXT_CSV_UTF8)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(export.content());
    }
}
