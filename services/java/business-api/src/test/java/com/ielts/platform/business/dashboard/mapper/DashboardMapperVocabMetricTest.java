package com.ielts.platform.business.dashboard.mapper;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归守卫：仪表盘「今日已背词数」的 SQL 口径。
 *
 * <p>背景（2026-12-26 治理）：{@code countTodayVocabReviewed} 一度读 V16 的旧表
 * {@code vocab_progress}，而该表自 V27 起就不再写入（长期 0 行），导致学员首页的今日背词数
 * 恒为 0。唯一的学习进度事实表是 {@code vocab_reviews}（每个 (user_id, word_id) 一行，
 * FSRS 状态 + last_review_at）。本测试把这条口径钉在 XML 层面，避免以后被改回旧表。
 *
 * <p>纯文本断言，不启动 Spring 上下文，因此可以在离线环境秒级执行。
 */
class DashboardMapperVocabMetricTest {

    private static final String MAPPER_XML = "mappers/dashboard/DashboardMapper.xml";
    private static final Pattern VOCAB_STATEMENT = Pattern.compile(
            "(?s)<select\\s+id=\"countTodayVocabReviewed\".*?</select>");

    @Test
    void vocabMetricReadsTheRealProgressTable() throws IOException {
        String xml = readMapperXml();

        Matcher statement = VOCAB_STATEMENT.matcher(xml);
        assertThat(statement.find())
                .as("DashboardMapper.xml 应保留 countTodayVocabReviewed 语句")
                .isTrue();
        String sql = statement.group();

        assertThat(sql).as("今日背词数必须统计 vocab_reviews").contains("vocab_reviews");
        assertThat(sql).as("vocab_progress 是 V16 旧表，V27 起不再写入，不得作为统计口径")
                .doesNotContain("vocab_progress");
        assertThat(sql).as("按用户过滤").contains("user_id");
        assertThat(sql).as("用半开区间 [startUtc, endUtc) 统计「今天」")
                .contains("last_review_at")
                .contains("startUtc")
                .contains("endUtc");
    }

    @Test
    void noDashboardStatementFallsBackToTheRetiredTable() throws IOException {
        // 注释里可以解释历史（说清 vocab_progress 为什么退役），SQL 本体不许再提它。
        String sqlOnly = readMapperXml().replaceAll("(?s)<!--.*?-->", "");

        int statementCount = countOccurrences(sqlOnly, "<select ");
        assertThat(statementCount).as("DashboardMapper 应有多条查询").isGreaterThan(0);

        assertThat(sqlOnly)
                .as("整个 DashboardMapper 的 SQL 都不应再引用 vocab_progress")
                .doesNotContain("vocab_progress");
    }

    private int countOccurrences(String text, String needle) {
        int count = 0;
        int index = text.indexOf(needle);
        while (index >= 0) {
            count++;
            index = text.indexOf(needle, index + needle.length());
        }
        return count;
    }

    private String readMapperXml() throws IOException {
        ClassPathResource resource = new ClassPathResource(MAPPER_XML);
        try (var in = resource.getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        }
    }
}
