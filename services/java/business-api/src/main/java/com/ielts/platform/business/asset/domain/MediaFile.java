package com.ielts.platform.business.asset.domain;

import java.nio.file.Path;

/** Resolved file to stream back from {@code GET /media/**}. */
public record MediaFile(
        Path path,
        String mimeType,
        long sizeBytes
) {
}
