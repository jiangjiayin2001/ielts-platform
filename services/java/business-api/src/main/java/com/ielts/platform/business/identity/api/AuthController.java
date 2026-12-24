package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.dto.AuthSession;
import com.ielts.platform.business.identity.dto.AuthTokens;
import com.ielts.platform.business.identity.dto.LoginRequest;
import com.ielts.platform.business.identity.dto.LogoutRequest;
import com.ielts.platform.business.identity.dto.RefreshRequest;
import com.ielts.platform.business.identity.dto.RegisterRequest;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.service.AuthService;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Frozen authentication endpoints (register, login, refresh, logout). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthSession>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthSession session = authService.register(request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(session));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthSession>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthSession session = authService.login(request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(session));
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthTokens>> refresh(
            @Valid @RequestBody RefreshRequest request,
            HttpServletRequest httpRequest
    ) {
        AuthTokens tokens = authService.refresh(request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(ApiResponse.ok(tokens));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Valid @RequestBody LogoutRequest request,
            HttpServletRequest httpRequest
    ) {
        authService.logout(request, CurrentUser.requireUserId(), ClientAddress.resolve(httpRequest));
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .build();
    }
}
