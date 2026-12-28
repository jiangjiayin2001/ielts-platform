package com.ielts.platform.business.ops.domain;

/** One asset-kind bucket of the upload storage section: file count and byte total. */
public record OpsStorageKindRow(
        String kind,
        long files,
        long bytes
) {
}
