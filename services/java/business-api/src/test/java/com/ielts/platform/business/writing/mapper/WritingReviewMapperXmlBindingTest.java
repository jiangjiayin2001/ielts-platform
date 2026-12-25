package com.ielts.platform.business.writing.mapper;

import com.ielts.platform.business.writing.domain.WritingReviewRow;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guard for {@code classpath:mappers/writing/WritingReviewMapper.xml}: the real Spring context
 * parses the XML into the MyBatis {@link Configuration}, the red lines hold (no dollar-brace
 * substitution, no wildcard projection, enumerated columns) and the conditional worker updates
 * only touch a row in the expected status.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.datasource.password=test-only-password",
                "spring.data.redis.password=test-only-password",
                "app.redis.monitor.enabled=false",
                "app.writing.worker.enabled=false",
                "spring.config.import=optional:configtree:/run/secrets/"
        }
)
class WritingReviewMapperXmlBindingTest {

    private static final String NAMESPACE =
            "com.ielts.platform.business.writing.mapper.WritingReviewMapper";
    private static final String MAPPER_XML = "mappers/writing/WritingReviewMapper.xml";
    private static final String ID = "00000000-0000-4000-8000-000000000001";
    private static final String USER_ID = "00000000-0000-4000-8000-000000000002";
    private static final Instant NOW = Instant.parse("2026-12-24T00:00:00Z");
    private static final Pattern SELECT_STAR = Pattern.compile("(?i)\\bSELECT\\s+\\*");

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    @Test
    void allMapperStatementsAreRegisteredFromXmlWithExpectedCommandTypes() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        assertThat(configuration.hasStatement(NAMESPACE + ".insert")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectByIdAndUserId")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectByUserHashAndVersion")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectByUserId")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectCompletedByRootAndVersion")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectPending")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".claimPending")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".markCompleted")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".markRetry")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".markFailed")).isTrue();

        assertThat(configuration.getMappedStatement(NAMESPACE + ".insert").getSqlCommandType())
                .isEqualTo(SqlCommandType.INSERT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectByIdAndUserId").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectPending").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".claimPending").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".markCompleted").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".markRetry").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".markFailed").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);

        assertThat(configuration.isMapUnderscoreToCamelCase()).isTrue();
    }

    @Test
    void resultMapMapsAllTwentyOneColumnsOntoTheRowRecord() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        String resultMapId = NAMESPACE + ".WritingReviewResultMap";

        assertThat(configuration.hasResultMap(resultMapId)).isTrue();
        ResultMap resultMap = configuration.getResultMap(resultMapId);
        assertThat(resultMap.getType()).isEqualTo(WritingReviewRow.class);
        assertThat(resultMap.getConstructorResultMappings()).hasSize(21);
        assertThat(resultMap.getConstructorResultMappings())
                .extracting("property")
                .containsExactly(
                        "id", "userId", "sessionId", "questionId", "taskType", "promptText",
                        "essayText", "essayHash", "wordCount", "status", "attemptCount",
                        "nextAttemptAt", "rootId", "version", "reportJson", "errorMessage",
                        "modelId", "rubricVersion", "createdAt", "updatedAt", "completedAt");

        MappedStatement selectById = configuration.getMappedStatement(NAMESPACE + ".selectByIdAndUserId");
        assertThat(selectById.getResultMaps()).hasSize(1);
        assertThat(selectById.getResultMaps().get(0).getId()).isEqualTo(resultMapId);
    }

    @Test
    void xmlTextFollowsNamingAndInjectionRedLines() throws IOException {
        String xml = mapperXml();

        assertThat(xml).contains(
                "<mapper namespace=\"" + NAMESPACE + "\">",
                "<sql id=\"Review_Columns\">",
                "<resultMap id=\"WritingReviewResultMap\"",
                "type=\"com.ielts.platform.business.writing.domain.WritingReviewRow\"",
                "<include refid=\"Review_Columns\"/>");
        assertThat(xml).contains("r.id, r.user_id, r.session_id, r.question_id, r.task_type");
        assertThat(xml).doesNotContain("${");
        assertThat(SELECT_STAR.matcher(xml).find()).isFalse();
        assertThat(xml.toLowerCase(Locale.ROOT)).doesNotContain("select *");
    }

    @Test
    void learnerReadsAreScopedByUserIdAndEnumerateColumns() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        Map<String, Object> byId = new HashMap<>();
        byId.put("id", ID);
        byId.put("userId", USER_ID);
        BoundSql selectById = configuration.getMappedStatement(NAMESPACE + ".selectByIdAndUserId")
                .getBoundSql(byId);
        String selectByIdSql = normalize(selectById.getSql());
        assertThat(selectByIdSql)
                .contains("FROM writing_reviews r WHERE r.id = ? AND r.user_id = ?");
        assertThat(selectByIdSql).doesNotContain("*");
        assertThat(selectById.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("id", "userId");

        Map<String, Object> byHash = new HashMap<>();
        byHash.put("userId", USER_ID);
        byHash.put("essayHash", "a".repeat(64));
        byHash.put("version", 2);
        BoundSql byHashSql = configuration.getMappedStatement(NAMESPACE + ".selectByUserHashAndVersion")
                .getBoundSql(byHash);
        assertThat(normalize(byHashSql.getSql())).endsWith(
                "WHERE r.user_id = ? AND r.essay_hash = ? AND r.version = ? LIMIT 1");
        assertThat(byHashSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId", "essayHash", "version");

        Map<String, Object> byUser = new HashMap<>();
        byUser.put("userId", USER_ID);
        byUser.put("limit", 20);
        BoundSql byUserSql = configuration.getMappedStatement(NAMESPACE + ".selectByUserId")
                .getBoundSql(byUser);
        assertThat(normalize(byUserSql.getSql())).endsWith(
                "WHERE r.user_id = ? ORDER BY r.created_at DESC, r.id DESC LIMIT ?");
        assertThat(byUserSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId", "limit");

        Map<String, Object> previous = new HashMap<>();
        previous.put("userId", USER_ID);
        previous.put("rootId", ID);
        previous.put("version", 1);
        BoundSql previousSql = configuration
                .getMappedStatement(NAMESPACE + ".selectCompletedByRootAndVersion")
                .getBoundSql(previous);
        String previousText = normalize(previousSql.getSql());
        assertThat(previousText).contains(
                "AND r.status = 'COMPLETED'",
                "AND (r.root_id = ? OR r.id = ?)");
        assertThat(previousSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("userId", "version", "rootId", "rootId");
    }

    @Test
    void insertBindsEveryColumnExplicitly() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        Map<String, Object> params = new HashMap<>();
        params.put("id", ID);
        params.put("userId", USER_ID);
        params.put("sessionId", null);
        params.put("questionId", null);
        params.put("taskType", "TASK2");
        params.put("promptText", "prompt");
        params.put("essayText", "essay");
        params.put("essayHash", "a".repeat(64));
        params.put("wordCount", 120);
        params.put("status", "PENDING");
        params.put("attemptCount", 0);
        params.put("nextAttemptAt", NOW);
        params.put("rootId", null);
        params.put("version", 1);
        params.put("createdAt", NOW);
        params.put("updatedAt", NOW);

        BoundSql insert = configuration.getMappedStatement(NAMESPACE + ".insert").getBoundSql(params);
        String sql = normalize(insert.getSql());
        assertThat(sql).startsWith("INSERT INTO writing_reviews (id, user_id, session_id");
        assertThat(insert.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly(
                        "id", "userId", "sessionId", "questionId", "taskType", "promptText",
                        "essayText", "essayHash", "wordCount", "status", "attemptCount",
                        "nextAttemptAt", "rootId", "version", "createdAt", "updatedAt");
    }

    @Test
    void workerStatementsAreConditionalUpdatesOnTheExpectedStatus() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        Map<String, Object> claim = new HashMap<>();
        claim.put("id", ID);
        claim.put("now", NOW);
        BoundSql claimSql = configuration.getMappedStatement(NAMESPACE + ".claimPending")
                .getBoundSql(claim);
        assertThat(normalize(claimSql.getSql())).isEqualTo(
                "UPDATE writing_reviews SET status = 'PROCESSING', "
                        + "attempt_count = attempt_count + 1, updated_at = ? "
                        + "WHERE id = ? AND status = 'PENDING'");
        assertThat(claimSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("now", "id");

        Map<String, Object> completed = new HashMap<>();
        completed.put("id", ID);
        completed.put("reportJson", "{}");
        completed.put("modelId", "rule-based-v1");
        completed.put("rubricVersion", "v1");
        completed.put("completedAt", NOW);
        BoundSql completedSql = configuration.getMappedStatement(NAMESPACE + ".markCompleted")
                .getBoundSql(completed);
        assertThat(normalize(completedSql.getSql())).isEqualTo(
                "UPDATE writing_reviews SET status = 'COMPLETED', report_json = ?, "
                        + "model_id = ?, rubric_version = ?, error_message = NULL, "
                        + "completed_at = ?, updated_at = ? "
                        + "WHERE id = ? AND status = 'PROCESSING'");
        assertThat(completedSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly(
                        "reportJson", "modelId", "rubricVersion", "completedAt", "completedAt", "id");

        Map<String, Object> retry = new HashMap<>();
        retry.put("id", ID);
        retry.put("nextAttemptAt", NOW);
        retry.put("updatedAt", NOW);
        BoundSql retrySql = configuration.getMappedStatement(NAMESPACE + ".markRetry")
                .getBoundSql(retry);
        assertThat(normalize(retrySql.getSql())).isEqualTo(
                "UPDATE writing_reviews SET status = 'PENDING', next_attempt_at = ?, updated_at = ? "
                        + "WHERE id = ? AND status = 'PROCESSING'");
        assertThat(retrySql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("nextAttemptAt", "updatedAt", "id");

        Map<String, Object> failed = new HashMap<>();
        failed.put("id", ID);
        failed.put("errorMessage", "boom");
        failed.put("updatedAt", NOW);
        BoundSql failedSql = configuration.getMappedStatement(NAMESPACE + ".markFailed")
                .getBoundSql(failed);
        assertThat(normalize(failedSql.getSql())).isEqualTo(
                "UPDATE writing_reviews SET status = 'FAILED', error_message = ?, updated_at = ? "
                        + "WHERE id = ? AND status = 'PROCESSING'");
        assertThat(failedSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("errorMessage", "updatedAt", "id");
    }

    @Test
    void pendingPollOnlySelectsPendingTasksWhoseBackoffElapsed() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        Map<String, Object> params = new HashMap<>();
        params.put("now", NOW);
        params.put("limit", 3);

        BoundSql boundSql = configuration.getMappedStatement(NAMESPACE + ".selectPending")
                .getBoundSql(params);
        String sql = normalize(boundSql.getSql());
        assertThat(sql).endsWith(
                "WHERE r.status = 'PENDING' AND (r.next_attempt_at IS NULL "
                        + "OR r.next_attempt_at <= ?) ORDER BY r.created_at ASC, r.id ASC LIMIT ?");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("now", "limit");
    }

    private static String mapperXml() throws IOException {
        ClassPathResource resource = new ClassPathResource(MAPPER_XML);
        assertThat(resource.exists()).as("classpath resource %s", MAPPER_XML).isTrue();
        try (InputStream in = resource.getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        }
    }

    private static String normalize(String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }
}
