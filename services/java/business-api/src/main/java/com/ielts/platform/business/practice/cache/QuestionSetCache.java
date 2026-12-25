package com.ielts.platform.business.practice.cache;

import com.ielts.platform.business.practice.domain.QuestionSetRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Best-effort short-lived cache for the learner's published question-set list.
 *
 * <p>Redis is never allowed to break the read path: every failure is swallowed so a cache outage
 * simply falls back to the database. Admin writes evict the key explicitly.
 */
@Component
public class QuestionSetCache {

    private static final Logger LOGGER = LoggerFactory.getLogger(QuestionSetCache.class);
    /**
     * v2：T42 给 QuestionSetRow 增加了 scene / difficulty / published / sortOrder / 套卷字段，
     * 旧 key 里的 JSON 缺 published 等字段，反序列化会把题组误判为未发布，因此换 key 版本。
     */
    private static final String KEY = "practice:question-sets:v2";
    /**
     * 60 秒：题集极少变化，短 TTL 既能扛住学员首页高频读，又能把管理员改动后的最多 stale 窗口
     * 限制在 1 分钟内（写操作还会主动 evict），同时避免缓存长期持有旧数据。
     */
    private static final Duration TTL = Duration.ofSeconds(60);
    private static final TypeReference<List<QuestionSetRow>> ROW_LIST_TYPE =
            new TypeReference<List<QuestionSetRow>>() {};

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public QuestionSetCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public Optional<List<QuestionSetRow>> get() {
        try {
            String json = redisTemplate.opsForValue().get(KEY);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            List<QuestionSetRow> rows = objectMapper.readValue(json, ROW_LIST_TYPE);
            return rows == null ? Optional.empty() : Optional.of(rows);
        } catch (RuntimeException ex) {
            LOGGER.debug("question_set_cache_read_failed key={}", KEY);
            return Optional.empty();
        }
    }

    public void put(List<QuestionSetRow> rows) {
        try {
            redisTemplate.opsForValue().set(KEY, objectMapper.writeValueAsString(rows), TTL);
        } catch (RuntimeException ex) {
            LOGGER.warn("question_set_cache_write_failed key={}", KEY);
        }
    }

    public void evict() {
        try {
            redisTemplate.delete(KEY);
        } catch (RuntimeException ex) {
            LOGGER.warn("question_set_cache_evict_failed key={}", KEY);
        }
    }
}
