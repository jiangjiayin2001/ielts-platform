package com.ielts.platform.business.asset.web;

import com.ielts.platform.business.asset.domain.AssetException;
import com.ielts.platform.business.asset.domain.MediaFile;
import com.ielts.platform.business.asset.service.AssetService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Public read endpoint for uploaded assets ({@code GET /media/**}). No token is required: the
 * security chain permits GET {@code /media/**} and the operations audit filter skips it.
 *
 * <p>The stored relative path is resolved by {@link AssetService#openMedia(String)}, which
 * rejects path traversal with 404 before touching the disk. The response carries the MIME type
 * recorded in the database, an immutable one-year cache header and {@code Accept-Ranges: bytes}
 * so {@code <audio>} can seek; returning a {@link Resource} lets Spring MVC answer HTTP Range
 * requests with 206 Partial Content.
 */
@RestController
public class MediaController {

    private static final String MEDIA_PREFIX = "/media/";

    private final AssetService assetService;

    public MediaController(AssetService assetService) {
        this.assetService = assetService;
    }

    @GetMapping("/media/**")
    public ResponseEntity<Resource> getMedia(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith(MEDIA_PREFIX)) {
            throw AssetException.notFound();
        }
        String relativePath = uri.substring(MEDIA_PREFIX.length());
        MediaFile media = assetService.openMedia(relativePath);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(media.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .body(new FileSystemResource(media.path()));
    }
}
