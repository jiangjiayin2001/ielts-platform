package com.ielts.platform.business.vocabulary.domain;

/** Error codes for the vocabulary slice (contracts/openapi/platform.yaml ErrorCode). */
public final class VocabularyErrorCodes {

    public static final String WORD_NOT_FOUND = "VOCAB_WORD_NOT_FOUND";
    public static final String STUDY_WORD_NOT_FOUND = "VOCABULARY_WORD_NOT_FOUND";
    public static final String RATING_INVALID = "VOCABULARY_RATING_INVALID";
    public static final String STUDY_MODE_INVALID = "VOCABULARY_STUDY_MODE_INVALID";
    public static final String BOOK_NOT_FOUND = "VOCABULARY_BOOK_NOT_FOUND";
    public static final String BOOK_NOT_ADDED = "VOCABULARY_BOOK_NOT_ADDED";
    public static final String ADMIN_WORD_NOT_FOUND = "ADMIN_VOCAB_WORD_NOT_FOUND";
    public static final String ADMIN_WORD_EXISTS = "ADMIN_VOCAB_WORD_EXISTS";
    public static final String FOLDER_NOT_FOUND = "VOCABULARY_FOLDER_NOT_FOUND";
    public static final String FOLDER_NAME_TAKEN = "VOCABULARY_FOLDER_NAME_TAKEN";
    public static final String FOLDER_NAME_INVALID = "VOCABULARY_FOLDER_NAME_INVALID";
    public static final String ADMIN_TAG_NOT_FOUND = "ADMIN_VOCAB_TAG_NOT_FOUND";
    public static final String ADMIN_TAG_EXISTS = "ADMIN_VOCAB_TAG_EXISTS";
    public static final String ADMIN_BOOK_NOT_FOUND = "ADMIN_VOCAB_BOOK_NOT_FOUND";
    public static final String ADMIN_BOOK_EXISTS = "ADMIN_VOCAB_BOOK_EXISTS";
    public static final String ADMIN_BOOK_LAST = "ADMIN_VOCAB_BOOK_LAST";

    public static final String MESSAGE_WORD_NOT_FOUND = "The word does not exist.";
    public static final String MESSAGE_RATING_INVALID = "The rating or study mode is invalid.";
    public static final String MESSAGE_STUDY_MODE_INVALID = "The study mode is invalid.";
    public static final String MESSAGE_BOOK_NOT_FOUND = "该词书不存在，请刷新后重试。";
    public static final String MESSAGE_BOOK_NOT_ADDED = "请先把这本词书加入学习，再继续操作。";
    public static final String MESSAGE_ADMIN_WORD_NOT_FOUND = "The word does not exist.";
    public static final String MESSAGE_ADMIN_WORD_EXISTS = "A word with the same spelling already exists.";
    public static final String MESSAGE_FOLDER_NOT_FOUND = "这个生词分类不存在或已被删除";
    public static final String MESSAGE_FOLDER_NAME_TAKEN = "已经有一个同名分类了，换个名字";
    public static final String MESSAGE_FOLDER_NAME_INVALID = "分类名需要 1–40 个字符";
    public static final String MESSAGE_ADMIN_TAG_NOT_FOUND = "这个标签不存在或已被删除。";
    public static final String MESSAGE_ADMIN_TAG_EXISTS = "已经有同名标签了，换个名字。";
    public static final String MESSAGE_ADMIN_BOOK_NOT_FOUND = "这个词书不存在或已被删除。";
    public static final String MESSAGE_ADMIN_BOOK_EXISTS = "已经有同名词书了，换个名字。";
    public static final String MESSAGE_ADMIN_BOOK_LAST = "至少需要保留一本词书。";

    private VocabularyErrorCodes() {
    }
}
