package com.ielts.platform.business.ops.api;

import com.ielts.platform.business.ops.dto.OpsHealthDto;
import com.ielts.platform.business.ops.dto.OpsMetricsDto;
import com.ielts.platform.business.ops.service.OpsHealthService;
import com.ielts.platform.business.ops.service.OpsMetricsService;
import com.ielts.platform.business.web.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations metrics and health endpoints (T51). Access is restricted to ROLE_OPS by
 * {@code SecurityPaths.OPS_PREFIX} and again in the services.
 */
@RestController
@RequestMapping("/api/v1/ops")
public class OpsMetricsController {

    private final OpsMetricsService opsMetricsService;
    private final OpsHealthService opsHealthService;

    public OpsMetricsController(
            OpsMetricsService opsMetricsService,
            OpsHealthService opsHealthService
    ) {
        this.opsMetricsService = opsMetricsService;
        this.opsHealthService = opsHealthService;
    }

    @GetMapping("/metrics")
    public ResponseEntity<ApiResponse<OpsMetricsDto>> getMetrics(
            @RequestParam(name = "windowHours", required = false) String windowHours
    ) {
        OpsMetricsDto data = opsMetricsService.getMetrics(windowHours);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<OpsHealthDto>> getHealth() {
        OpsHealthDto data = opsHealthService.getHealth();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
