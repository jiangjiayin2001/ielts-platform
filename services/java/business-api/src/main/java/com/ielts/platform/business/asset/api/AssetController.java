package com.ielts.platform.business.asset.api;

import com.ielts.platform.business.asset.dto.AssetDeletedDto;
import com.ielts.platform.business.asset.dto.AssetItemDto;
import com.ielts.platform.business.asset.dto.AssetListDataDto;
import com.ielts.platform.business.asset.service.AssetService;
import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.web.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Administrator asset endpoints (T55): upload, paginated library list and delete. Access is
 * restricted to ROLE_ADMIN by {@code SecurityPaths.ADMIN_ASSETS}, {@code SecurityPaths.ADMIN_PREFIX}
 * and again in {@link AssetService}. The public read endpoint lives in
 * {@code com.ielts.platform.business.asset.web.MediaController}.
 */
@RestController
@RequestMapping("/api/v1/admin/assets")
public class AssetController {

    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AssetItemDto>> uploadAsset(
            @RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "kind", required = false) String kind,
            HttpServletRequest httpRequest
    ) {
        AssetItemDto data = assetService.uploadAsset(
                file, kind, ClientAddress.resolve(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<AssetListDataDto>> listAssets(
            @RequestParam(name = "kind", required = false) String kind,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "pageSize", required = false) Integer pageSize
    ) {
        AssetListDataDto data = assetService.listAssets(kind, keyword, page, pageSize);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }

    @DeleteMapping("/{assetId}")
    public ResponseEntity<ApiResponse<AssetDeletedDto>> deleteAsset(
            @PathVariable("assetId") String assetId,
            HttpServletRequest httpRequest
    ) {
        AssetDeletedDto data = assetService.deleteAsset(assetId, ClientAddress.resolve(httpRequest));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(data));
    }
}
