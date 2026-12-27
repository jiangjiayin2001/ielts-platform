package com.ielts.platform.business.admin.account.api;

import com.ielts.platform.business.admin.account.dto.AccountSessionsRevokedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountCreatedDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountItemDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountListDataDto;
import com.ielts.platform.business.admin.account.dto.AdminAccountResetDataDto;
import com.ielts.platform.business.admin.account.dto.CreateAccountRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountRoleRequest;
import com.ielts.platform.business.admin.account.dto.UpdateAccountStatusRequest;
import com.ielts.platform.business.admin.account.service.AccountService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Administrator account management endpoints (T53b). Access is restricted to ROLE_ADMIN by
 * {@code SecurityPaths.ADMIN_PREFIX} (/api/v1/admin/**) and again in {@link AccountService}.
 * OPS accounts are never created or modified through these endpoints.
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AdminAccountController {

    private static final String ACCOUNT_PATH = "/api/v1/admin/accounts/";

    private final AccountService accountService;

    public AdminAccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AdminAccountListDataDto>> listAccounts(
            @RequestParam(name = "role", required = false) String role,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "pageSize", required = false) Integer pageSize
    ) {
        AdminAccountListDataDto data = accountService.listAccounts(
                role, status, keyword, page, pageSize);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<AdminAccountItemDto>> getAccount(
            @PathVariable("userId") String userId
    ) {
        AdminAccountItemDto data = accountService.getAccount(userId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminAccountCreatedDataDto>> createAccount(
            @Valid @RequestBody CreateAccountRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminAccountCreatedDataDto data = accountService.createAccount(
                request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(ACCOUNT_PATH + data.account().userId()))
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{userId}/status")
    public ResponseEntity<ApiResponse<AdminAccountItemDto>> updateAccountStatus(
            @PathVariable("userId") String userId,
            @Valid @RequestBody UpdateAccountStatusRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminAccountItemDto data = accountService.updateStatus(
                userId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PatchMapping("/{userId}/role")
    public ResponseEntity<ApiResponse<AdminAccountItemDto>> updateAccountRole(
            @PathVariable("userId") String userId,
            @Valid @RequestBody UpdateAccountRoleRequest request,
            HttpServletRequest httpRequest
    ) {
        AdminAccountItemDto data = accountService.updateRole(
                userId, request, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{userId}/reset-password")
    public ResponseEntity<ApiResponse<AdminAccountResetDataDto>> resetAccountPassword(
            @PathVariable("userId") String userId,
            HttpServletRequest httpRequest
    ) {
        AdminAccountResetDataDto data = accountService.resetPassword(
                userId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @PostMapping("/{userId}/sessions/revoke")
    public ResponseEntity<ApiResponse<AccountSessionsRevokedDataDto>> revokeAccountSessions(
            @PathVariable("userId") String userId,
            HttpServletRequest httpRequest
    ) {
        AccountSessionsRevokedDataDto data = accountService.revokeSessions(
                userId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
