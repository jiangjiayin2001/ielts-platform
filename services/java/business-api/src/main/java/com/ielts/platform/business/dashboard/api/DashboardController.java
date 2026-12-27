package com.ielts.platform.business.dashboard.api;

import com.ielts.platform.business.dashboard.dto.DashboardDataDto;
import com.ielts.platform.business.dashboard.service.DashboardService;
import com.ielts.platform.business.web.ApiResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student dashboard endpoint (T38). Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.DASHBOARD} and again in {@link DashboardService}.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DashboardDataDto>> getDashboard() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(dashboardService.getDashboard()));
    }
}
