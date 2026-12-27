package com.ielts.platform.business.asset.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Asset-upload failure mapped by {@code AssetExceptionHandler} to the unified error envelope.
 * Carries only a contract error code and message; never file paths or stack traces.
 */
public final class AssetException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private AssetException(HttpStatus status, String code, String message, List<ApiError.FieldViolation> details) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static AssetException typeNotAllowed() {
        return new AssetException(
                HttpStatus.BAD_REQUEST,
                AssetErrorCodes.ASSET_TYPE_NOT_ALLOWED,
                AssetErrorCodes.MESSAGE_TYPE_NOT_ALLOWED,
                List.of()
        );
    }

    public static AssetException tooLarge() {
        return new AssetException(
                HttpStatus.PAYLOAD_TOO_LARGE,
                AssetErrorCodes.ASSET_TOO_LARGE,
                AssetErrorCodes.MESSAGE_TOO_LARGE,
                List.of()
        );
    }

    public static AssetException notFound() {
        return new AssetException(
                HttpStatus.NOT_FOUND,
                AssetErrorCodes.ASSET_NOT_FOUND,
                AssetErrorCodes.MESSAGE_NOT_FOUND,
                List.of()
        );
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<ApiError.FieldViolation> details() {
        return details;
    }
}
