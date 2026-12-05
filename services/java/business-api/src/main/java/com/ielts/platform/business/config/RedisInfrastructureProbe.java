package com.ielts.platform.business.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
@Profile("redis-probe")
public class RedisInfrastructureProbe implements ApplicationRunner {

    private static final Duration PROBE_TTL = Duration.ofMinutes(1);

    private final StringRedisTemplate redisTemplate;

    public RedisInfrastructureProbe(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        String key = "ielts:infra:probe:" + UUID.randomUUID();
        String value = UUID.randomUUID().toString();
        try {
            redisTemplate.opsForValue().set(key, value, PROBE_TTL);
            String restored = redisTemplate.opsForValue().get(key);
            if (!value.equals(restored)) {
                throw new IllegalStateException("Redis cache read/write probe returned an unexpected value");
            }
        }
        finally {
            redisTemplate.delete(key);
        }
    }
}