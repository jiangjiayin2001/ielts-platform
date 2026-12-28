package com.ielts.platform.business.ops.api;

import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.ops.dto.OpsEventDetailDto;
import com.ielts.platform.business.ops.dto.OpsEventListDataDto;
import com.ielts.platform.business.ops.dto.OpsPurgedDto;
import com.ielts.platform.business.ops.service.OpsEventQueryService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operations event endpoints (T51): filtered list, detail and retention purge. Access is
 * restricted to ROLE_OPS by {@code SecurityPaths.OPS_PREFIX} and again in
 * {@link OpsEventQueryService}. Query parameters are accepted as raw strings so every invalid
 * value is reported as the OPS_* error code instead of a framework error.
 */
@RestController
@RequestMapping("/api/v1/ops/events")
public class OpsEventController {

    private final OpsEventQueryService opsEventQueryService;

    public OpsEventController(OpsEventQueryService opsEventQueryService) {
        this.opsEventQueryService = opsEventQueryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<OpsEventListDataDto>> listEvents(
            @RequestParam(name = "level", required = false) String level,
            @RequestParam(name = "eventType", required = false) String eventType,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "page", required = false) String page,
            @RequestParam(name = "pageSize", required = false) String pageSize
    ) {
        OpsEventListDataDto data = opsEventQueryService.listEvents(
                level, eventType, keyword, from, to, page, pageSize);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{eventId}")
    public ResponseEntity<ApiResponse<OpsEventDetailDto>> getEvent(
            @PathVariable("eventId") String eventId
    ) {
        OpsEventDetailDto data = opsEventQueryService.getEvent(eventId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping
    public ResponseEntity<ApiResponse<OpsPurgedDto>> purgeEvents(
            @RequestParam(name = "beforeDays", required = false) String beforeDays,
            HttpServletRequest httpRequest
    ) {
        OpsPurgedDto data = opsEventQueryService.purgeEvents(
                beforeDays, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
