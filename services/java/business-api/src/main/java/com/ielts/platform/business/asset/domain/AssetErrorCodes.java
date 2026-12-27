package com.ielts.platform.business.asset.domain;

/**
 * Stable error codes for asset uploads, mirrored verbatim in
 * {@code contracts/openapi/platform.yaml} and the web client's {@code errorCodes.ts}.
 */
public final class AssetErrorCodes {

    public static final String ASSET_TYPE_NOT_ALLOWED = "ASSET_TYPE_NOT_ALLOWED";
    public static final String ASSET_TOO_LARGE = "ASSET_TOO_LARGE";
    public static final String ASSET_NOT_FOUND = "ASSET_NOT_FOUND";

    public static final String MESSAGE_TYPE_NOT_ALLOWED = "Unsupported file type.";
    public static final String MESSAGE_TOO_LARGE = "The file exceeds the size limit.";
    public static final String MESSAGE_NOT_FOUND = "The asset does not exist.";

    private AssetErrorCodes() {
    }
}
