package com.ielts.platform.business.ops.api;

import com.ielts.platform.business.ops.dto.OpsSystemDto;
import com.ielts.platform.business.ops.service.OpsSystemService;
import com.ielts.platform.business.web.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations system and capacity snapshot (T98). Access is restricted to ROLE_OPS by
 * {@code SecurityPaths.OPS_PREFIX} and again in {@link OpsSystemService}. The response is
 * read-only and marked {@code no-store} because it carries live runtime numbers.
 */
@RestController
@RequestMapping("/api/v1/ops")
public class OpsSystemController {

    private final OpsSystemService opsSystemService;

    public OpsSystemController(OpsSystemService opsSystemService) {
        this.opsSystemService = opsSystemService;
    }

    @GetMapping("/system")
    public ResponseEntity<ApiResponse<OpsSystemDto>> getSystem() {
        OpsSystemDto data = opsSystemService.getSystem();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
