package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Converts the three question JSON columns to / from the shared domain records (T58). */
public final class QuestionPayloadCodec {

    private final ObjectMapper objectMapper;

    public QuestionPayloadCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public QuestionContent readContent(String json) {
        if (json == null || json.isBlank()) {
            return new QuestionContent(
                    null, java.util.List.of(), null, null, java.util.List.of(),
                    null, null, null, null, null, null, null, null);
        }
        try {
            return objectMapper.readValue(json, QuestionContent.class);
        } catch (JacksonException ex) {
            throw AuthException.validation("content", "题干格式不正确");
        }
    }

    public QuestionAnswer readAnswer(String json) {
        if (json == null || json.isBlank()) {
            return new QuestionAnswer(null, java.util.List.of());
        }
        try {
            QuestionAnswer answer = objectMapper.readValue(json, QuestionAnswer.class);
            return answer == null ? new QuestionAnswer(null, java.util.List.of()) : answer;
        } catch (JacksonException ex) {
            throw AuthException.validation("answer", "答案格式不正确");
        }
    }

    public QuestionExplanation readExplanation(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, QuestionExplanation.class);
        } catch (JacksonException ex) {
            throw AuthException.validation("explanation", "解析格式不正确");
        }
    }

    public String writeContent(QuestionContent content) {
        try {
            return objectMapper.writeValueAsString(content);
        } catch (JacksonException ex) {
            throw AuthException.validation("content", "题干格式不正确");
        }
    }

    public String writeAnswer(QuestionAnswer answer) {
        try {
            return objectMapper.writeValueAsString(answer);
        } catch (JacksonException ex) {
            throw AuthException.validation("answer", "答案格式不正确");
        }
    }

    public String writeExplanation(QuestionExplanation explanation) {
        if (explanation == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(explanation);
        } catch (JacksonException ex) {
            throw AuthException.validation("explanation", "解析格式不正确");
        }
    }
}
