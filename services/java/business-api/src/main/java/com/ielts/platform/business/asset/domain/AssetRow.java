package com.ielts.platform.business.asset.domain;

import java.time.Instant;

/**
 * One row of {@code assets}. {@code storagePath} is relative to the storage root
 * ({@code yyyy/MM/{uuid}.{ext}}); {@code uploadedBy} may be null for historical rows.
 */
public record AssetRow(
        String id,
        String kind,
        String mimeType,
        long sizeBytes,
        String checksumSha256,
        String originalName,
        String storagePath,
        String uploadedBy,
        Instant createdAt
) {
}
