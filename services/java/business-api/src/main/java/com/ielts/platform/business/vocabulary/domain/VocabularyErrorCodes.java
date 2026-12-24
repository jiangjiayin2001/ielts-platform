package com.ielts.platform.business.vocabulary.domain;

/** Error codes for the vocabulary slice (contracts/openapi/platform.yaml ErrorCode). */
public final class VocabularyErrorCodes {

    public static final String WORD_NOT_FOUND = "VOCAB_WORD_NOT_FOUND";
    public static final String ADMIN_WORD_NOT_FOUND = "ADMIN_VOCAB_WORD_NOT_FOUND";
    public static final String ADMIN_WORD_EXISTS = "ADMIN_VOCAB_WORD_EXISTS";

    public static final String MESSAGE_WORD_NOT_FOUND = "The word does not exist.";
    public static final String MESSAGE_ADMIN_WORD_NOT_FOUND = "The word does not exist.";
    public static final String MESSAGE_ADMIN_WORD_EXISTS = "A word with the same spelling already exists.";

    private VocabularyErrorCodes() {
    }
}
