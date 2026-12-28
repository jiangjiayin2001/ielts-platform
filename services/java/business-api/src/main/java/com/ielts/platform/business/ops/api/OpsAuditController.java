package com.ielts.platform.business.ops.api;

import com.ielts.platform.business.ops.dto.OpsAuditItemDto;
import com.ielts.platform.business.ops.dto.OpsAuditListDataDto;
import com.ielts.platform.business.ops.service.OpsAuditQueryService;
import com.ielts.platform.business.web.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations audit trail endpoints (T98): filtered list and single-row detail over
 * {@code audit_logs}. Access is restricted to ROLE_OPS by {@code SecurityPaths.OPS_PREFIX} and
 * again in {@link OpsAuditQueryService}. Query parameters are accepted as raw strings so every
 * invalid value is reported as an OPS_* error code instead of a framework error.
 */
@RestController
@RequestMapping("/api/v1/ops/audit")
public class OpsAuditController {

    private final OpsAuditQueryService opsAuditQueryService;

    public OpsAuditController(OpsAuditQueryService opsAuditQueryService) {
        this.opsAuditQueryService = opsAuditQueryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<OpsAuditListDataDto>> listAudit(
            @RequestParam(name = "actorRole", required = false) String actorRole,
            @RequestParam(name = "action", required = false) String action,
            @RequestParam(name = "result", required = false) String result,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "pageSize", required = false) String pageSize
    ) {
        OpsAuditListDataDto data = opsAuditQueryService.listAudit(
                actorRole, action, result, keyword, from, to, page, pageSize);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{auditId}")
    public ResponseEntity<ApiResponse<OpsAuditItemDto>> getAudit(
            @PathVariable("auditId") String auditId
    ) {
        OpsAuditItemDto data = opsAuditQueryService.getAudit(auditId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
