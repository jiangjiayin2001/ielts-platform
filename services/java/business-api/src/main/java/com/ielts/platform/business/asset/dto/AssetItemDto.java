package com.ielts.platform.business.asset.dto;

/**
 * Public view of one uploaded asset. {@code url} is the public {@code /media/...} path built
 * from {@code app.storage.public-base-path} plus the relative storage path.
 */
public record AssetItemDto(
        String assetId,
        String kind,
        String url,
        String originalName,
        long sizeBytes,
        String mimeType,
        String checksumSha256,
        String createdAt
) {
}
