package com.ielts.platform.business.vocabulary.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Vocabulary-slice failure mapped by {@code VocabularyExceptionHandler}. Field validation reuses
 * the shared {@code AuthException} + global handler and role failures reuse the security handlers.
 */
public final class VocabularyException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private VocabularyException(HttpStatus status, String code, String message, List<ApiError.FieldViolation> details) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static VocabularyException wordNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.WORD_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_WORD_NOT_FOUND, List.of());
    }

    /** Study endpoints use the dedicated {@code VOCABULARY_WORD_NOT_FOUND} code (T57). */
    public static VocabularyException studyWordNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.STUDY_WORD_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_WORD_NOT_FOUND, List.of());
    }

    /** Invalid rating or study mode on the study answer endpoint (T57). */
    public static VocabularyException ratingInvalid() {
        return new VocabularyException(HttpStatus.BAD_REQUEST,
                VocabularyErrorCodes.RATING_INVALID,
                VocabularyErrorCodes.MESSAGE_RATING_INVALID, List.of());
    }

    /** 题型代码不认识时单独报错，避免把「题型错了」误报成「评分非法」。 */
    public static VocabularyException studyModeInvalid() {
        return new VocabularyException(HttpStatus.BAD_REQUEST,
                VocabularyErrorCodes.STUDY_MODE_INVALID,
                VocabularyErrorCodes.MESSAGE_STUDY_MODE_INVALID, List.of());
    }

    /** 学员切到一本不存在的词书：按资源不存在返回 404。 */
    public static VocabularyException bookNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.BOOK_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_BOOK_NOT_FOUND, List.of());
    }

    /** 学员对一本尚未加入学习的词书做切换/改计划/移除：按未加入返回 409。 */
    public static VocabularyException bookNotAdded() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.BOOK_NOT_ADDED,
                VocabularyErrorCodes.MESSAGE_BOOK_NOT_ADDED, List.of());
    }

    /**
     * 入口校验失败：学员没有任何有效学习词书。返回 409 而不是 400，因为请求本身合法，
     * 只是当前账号状态不允许开始学习；前端据此跳到词书选择页。
     */
    public static VocabularyException bookRequired() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.BOOK_REQUIRED,
                VocabularyErrorCodes.MESSAGE_BOOK_REQUIRED, List.of());
    }

    /** 已选词书里没有任何单词，生成不出任务。 */
    public static VocabularyException bookEmpty() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.BOOK_EMPTY,
                VocabularyErrorCodes.MESSAGE_BOOK_EMPTY, List.of());
    }

    /** 学习计划参数非法：带上出错字段，前端可直接定位到输入框。 */
    public static VocabularyException planInvalid(String field, String message) {
        return new VocabularyException(HttpStatus.BAD_REQUEST,
                VocabularyErrorCodes.PLAN_INVALID,
                message,
                List.of(new ApiError.FieldViolation(field, message)));
    }

    /**
     * 生词本分类不存在，或不属于当前学员。两种情况共用 404，避免泄露别人有哪些分类。
     */    public static VocabularyException folderNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.FOLDER_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_FOLDER_NOT_FOUND, List.of());
    }

    /** 同一学员不允许两个同名分类。 */
    public static VocabularyException folderNameTaken() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.FOLDER_NAME_TAKEN,
                VocabularyErrorCodes.MESSAGE_FOLDER_NAME_TAKEN, List.of());
    }

    /** 分类名为空或超长，按字段校验的形式返回，便于前端定位到输入框。 */
    public static VocabularyException folderNameInvalid() {
        return new VocabularyException(HttpStatus.BAD_REQUEST,
                VocabularyErrorCodes.FOLDER_NAME_INVALID,
                VocabularyErrorCodes.MESSAGE_FOLDER_NAME_INVALID,
                List.of(new ApiError.FieldViolation("name", VocabularyErrorCodes.MESSAGE_FOLDER_NAME_INVALID)));
    }

    /** 学员自建词书：不是自己建的书（或已被删除），与「不存在」共用 404，避免泄露他人书单。 */
    public static VocabularyException customBookNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.CUSTOM_BOOK_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_CUSTOM_BOOK_NOT_FOUND, List.of());
    }

    /** 学员自建词书：同一学员不允许两本同名书（数据库唯一键兜底）。 */
    public static VocabularyException customBookNameTaken() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.CUSTOM_BOOK_NAME_TAKEN,
                VocabularyErrorCodes.MESSAGE_CUSTOM_BOOK_NAME_TAKEN, List.of());
    }

    /** 学员自建词书字段非法：带字段名，前端可直接定位输入框。 */
    public static VocabularyException customBookInvalid(String field, String message) {
        return new VocabularyException(HttpStatus.BAD_REQUEST,
                VocabularyErrorCodes.CUSTOM_BOOK_INVALID,
                message,
                List.of(new ApiError.FieldViolation(field, message)));
    }

    /** 学员自建词书数量达到上限。 */
    public static VocabularyException customBookLimit() {
        return new VocabularyException(HttpStatus.CONFLICT,
                VocabularyErrorCodes.CUSTOM_BOOK_LIMIT,
                VocabularyErrorCodes.MESSAGE_CUSTOM_BOOK_LIMIT, List.of());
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
