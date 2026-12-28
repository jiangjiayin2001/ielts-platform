package com.ielts.platform.business.writing.config;

import com.ielts.platform.business.writing.domain.AiServiceWritingReviewer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Wires the optional AI-service-backed writing reviewer (T85).
 *
 * <p>On by default since T93 ({@code app.writing.ai.enabled} defaults to {@code true} in
 * {@code application.yml}); set {@code APP_WRITING_AI_ENABLED=false} to get the pure rule engine back
 * without touching code. When enabled but the AI service is unhealthy, {@code DegradingWritingReviewer}
 * still answers from the rules and records {@code model_id = rule-based-v1-fallback}.
 */
@Configuration
public class WritingProviderConfiguration {

    @Bean
    @ConditionalOnProperty(name = "app.writing.ai.enabled", havingValue = "true")
    AiServiceWritingReviewer aiServiceWritingReviewer(
            @Value("${app.writing.ai.base-url:http://ai-service:8000}") String baseUrl,
            @Value("${app.writing.ai.read-timeout:3s}") Duration readTimeout,
            @Value("${app.writing.ai.connect-timeout:1s}") Duration connectTimeout
    ) {
        return new AiServiceWritingReviewer(baseUrl, readTimeout, connectTimeout);
    }
}
