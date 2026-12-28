package com.ielts.platform.business.goals.api;

import com.ielts.platform.business.goals.dto.LearningGoalsDto;
import com.ielts.platform.business.goals.dto.UpdateGoalsRequest;
import com.ielts.platform.business.goals.service.GoalsService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Student learning-goal endpoints (T38). Access is restricted to ROLE_STUDENT by
 * {@code SecurityPaths.GOALS} and again in {@link GoalsService}. No endpoint accepts a learner id:
 * ownership always comes from the access token.
 */
@RestController
@RequestMapping("/api/v1/goals")
public class GoalsController {

    private final GoalsService goalsService;

    public GoalsController(GoalsService goalsService) {
        this.goalsService = goalsService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<LearningGoalsDto>> getGoals() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(goalsService.getGoals()));
    }

    @PutMapping
    public ResponseEntity<ApiResponse<LearningGoalsDto>> updateGoals(
            @Valid @RequestBody UpdateGoalsRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = ClientAddress.resolve(httpRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(goalsService.updateGoals(request, clientIp)));
    }
}
