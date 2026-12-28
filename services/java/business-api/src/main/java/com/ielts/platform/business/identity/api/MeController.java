package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.dto.ChangePasswordRequest;
import com.ielts.platform.business.identity.dto.MeResponse;
import com.ielts.platform.business.identity.dto.PasswordChangedDto;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.service.AuthService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/v1/me returns the database role, never the possibly stale JWT claim. */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final AuthService authService;

    public MeController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<MeResponse>> me() {
        MeResponse response = authService.me(CurrentUser.requireUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(response));
    }

    @PostMapping("/password")
    public ResponseEntity<ApiResponse<PasswordChangedDto>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        PasswordChangedDto response = authService.changePassword(
                CurrentUser.requireUserId(),
                request,
                ClientAddress.resolve(httpRequest)
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(response));
    }
}
