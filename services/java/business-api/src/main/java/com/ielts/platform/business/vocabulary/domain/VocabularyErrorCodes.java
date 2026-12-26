package com.ielts.platform.business.vocabulary.domain;

/** Error codes for the vocabulary slice (contracts/openapi/platform.yaml ErrorCode). */
public final class VocabularyErrorCodes {

    public static final String WORD_NOT_FOUND = "VOCAB_WORD_NOT_FOUND";
    public static final String STUDY_WORD_NOT_FOUND = "VOCABULARY_WORD_NOT_FOUND";
    public static final String RATING_INVALID = "VOCABULARY_RATING_INVALID";
    public static final String STUDY_MODE_INVALID = "VOCABULARY_STUDY_MODE_INVALID";
    public static final String BOOK_NOT_FOUND = "VOCABULARY_BOOK_NOT_FOUND";
    public static final String BOOK_NOT_ADDED = "VOCABULARY_BOOK_NOT_ADDED";
    /** 入口校验：一本词书都没选，不允许开始学习。 */
    public static final String BOOK_REQUIRED = "VOCABULARY_BOOK_REQUIRED";
    /** 选了词书但书里没有词，生成不了任务。 */
    public static final String BOOK_EMPTY = "VOCABULARY_BOOK_EMPTY";
    /** 学习计划参数非法（每日新词/复习数量、题型开关、学习范围）。 */
    public static final String PLAN_INVALID = "VOCABULARY_PLAN_INVALID";
    /** 学员自建词书：不是自己建的书（或已删除），按资源不存在返回。 */
    public static final String CUSTOM_BOOK_NOT_FOUND = "VOCABULARY_CUSTOM_BOOK_NOT_FOUND";
    /** 学员自建词书：同名词书已存在。 */
    public static final String CUSTOM_BOOK_NAME_TAKEN = "VOCABULARY_CUSTOM_BOOK_NAME_TAKEN";
    /** 学员自建词书：字段非法（书名、简介、难度、考试类型）。 */
    public static final String CUSTOM_BOOK_INVALID = "VOCABULARY_CUSTOM_BOOK_INVALID";
    /** 学员自建词书：数量达到上限。 */
    public static final String CUSTOM_BOOK_LIMIT = "VOCABULARY_CUSTOM_BOOK_LIMIT";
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
    public static final String MESSAGE_BOOK_REQUIRED = "请先选择至少一本词书，再开始背单词。";
    public static final String MESSAGE_BOOK_EMPTY = "这本词书还没有单词，换一本词书试试。";
    public static final String MESSAGE_PLAN_INVALID = "学习计划参数不合法。";
    public static final String MESSAGE_CUSTOM_BOOK_NOT_FOUND = "这本词书不存在，或不是你自建的。";
    public static final String MESSAGE_CUSTOM_BOOK_NAME_TAKEN = "你已经有一本同名词书了，换个名字。";
    public static final String MESSAGE_CUSTOM_BOOK_INVALID = "词书信息不合法。";
    public static final String MESSAGE_CUSTOM_BOOK_LIMIT = "自建词书最多 20 本，先删掉用不上的再建。";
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
