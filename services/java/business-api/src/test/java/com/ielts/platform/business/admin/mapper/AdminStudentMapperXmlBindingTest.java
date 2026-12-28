package com.ielts.platform.business.admin.mapper;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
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
 * T14-2 (ADR 0007) verify-phase guard: proves the real Spring context parses
 * {@code classpath:mappers/admin/AdminStudentMapper.xml} and that the generated SQL obeys the
 * persistence red lines — explicit columns, no {@code ${}}, mandatory LIMIT/OFFSET, whitelisted
 * ORDER BY, STUDENT role bound on every statement, and the two conditional UPDATE variants from
 * ADR 0004 / D19.
 *
 * <p>The context starts without opening a MySQL connection (Hikari is lazy), matching the other
 * {@code @SpringBootTest} slices in this module.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.datasource.password=test-only-password",
                "spring.data.redis.password=test-only-password",
                "app.redis.monitor.enabled=false",
                "spring.config.import=optional:configtree:/run/secrets/"
        }
)
class AdminStudentMapperXmlBindingTest {

    private static final String NAMESPACE = "com.ielts.platform.business.admin.mapper.AdminStudentMapper";
    private static final String MAPPER_XML = "mappers/admin/AdminStudentMapper.xml";
    private static final Pattern SELECT_STAR = Pattern.compile("(?i)\\bSELECT\\s+\\*");
    private static final String STUDENT_ID = "00000000-0000-4000-8000-000000000001";

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    // --- MyBatis configuration really loaded the XML ---

    @Test
    void allFiveMapperStatementsAreRegisteredFromXmlWithExpectedCommandTypes() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        assertThat(configuration.hasStatement(NAMESPACE + ".selectStudents")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".countStudents")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectStudentById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".updateStatusIfExpected")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".updateStatusIfDifferent")).isTrue();

        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectStudents").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".countStudents").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectStudentById").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".updateStatusIfExpected").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".updateStatusIfDifferent").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
    }

    @Test
    void adminStudentResultMapBindsAllTenRecordComponentsInOrder() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        String resultMapId = NAMESPACE + ".AdminStudentResultMap";

        assertThat(configuration.hasResultMap(resultMapId)).isTrue();

        ResultMap resultMap = configuration.getResultMap(resultMapId);
        assertThat(resultMap.getType()).isEqualTo(AdminStudentRecord.class);
        assertThat(resultMap.getConstructorResultMappings()).hasSize(10);
        assertThat(resultMap.getConstructorResultMappings())
                .extracting("property")
                .containsExactly(
                        "id", "email", "displayName", "status", "role",
                        "timezone", "locale", "createdAt", "lastLoginAt", "activeSessionCount"
                );

        for (String statement : new String[]{".selectStudents", ".selectStudentById"}) {
            MappedStatement mappedStatement = configuration.getMappedStatement(NAMESPACE + statement);
            assertThat(mappedStatement.getResultMaps()).hasSize(1);
            assertThat(mappedStatement.getResultMaps().get(0).getId()).isEqualTo(resultMapId);
        }
    }

    // --- static XML red lines (raw classpath text) ---

    @Test
    void xmlTextFollowsNamingAndInjectionRedLines() throws IOException {
        String xml = mapperXml();

        java.util.regex.Matcher namespaceMatcher =
                Pattern.compile("<mapper\\s+namespace=\"([^\"]+)\"").matcher(xml);
        assertThat(namespaceMatcher.find()).isTrue();
        assertThat(namespaceMatcher.group(1)).isEqualTo(NAMESPACE);

        assertThat(xml).doesNotContain("${");
        assertThat(SELECT_STAR.matcher(xml).find()).isFalse();
        assertThat(xml.toLowerCase(Locale.ROOT)).doesNotContain("select *");

        // Shared column list + shared WHERE fragment, both referenced through <include>.
        assertThat(xml).contains("<sql id=\"Student_Columns\">");
        assertThat(xml).contains("<sql id=\"Student_Where\">");
        assertThat(xml).contains("<include refid=\"Student_Columns\"/>");
        assertThat(xml).contains("<include refid=\"Student_Where\"/>");

        // Every statement that can return many rows must be bounded by LIMIT.
        assertThat(xml).contains("LIMIT #{limit, jdbcType=INTEGER} OFFSET #{offset, jdbcType=BIGINT}");

        // ORDER BY must be resolved from literals, never from request text.
        assertThat(xml).doesNotContain("${sortColumn}");
        assertThat(xml).contains("<when test=\"sortKey == 'LAST_LOGIN_AT'\">u.last_login_at</when>");
        assertThat(xml).contains("<when test=\"sortKey == 'DISPLAY_NAME'\">p.display_name</when>");
    }

    // --- bound SQL produced by MyBatis (what actually reaches JDBC) ---

    @Test
    void listQueryBindsFilterAndAddsMandatoryLimitAndWhitelistedOrderBy() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + ".selectStudents");

        BoundSql noFilter = statement.getBoundSql(listParams(null, null, "CREATED_AT", true));
        String sql = normalize(noFilter.getSql());

        assertThat(sql).contains("SELECT u.id, u.email, p.display_name, u.role, u.status, u.created_at, "
                + "u.last_login_at, p.`timezone`, p.locale");
        assertThat(sql).contains("0 AS active_session_count FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id");
        assertThat(sql).contains("WHERE u.role = ?");
        assertThat(sql).doesNotContain("*");
        assertThat(sql).contains("ORDER BY u.created_at DESC , u.id ASC LIMIT ? OFFSET ?");
        assertThat(noFilter.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("role", "limit", "offset");

        BoundSql withFilter = statement.getBoundSql(listParams("ACTIVE", "%lee%", "DISPLAY_NAME", false));
        String filteredSql = normalize(withFilter.getSql());
        assertThat(filteredSql).contains("AND u.status = ?");
        assertThat(filteredSql).contains("ESCAPE '!'");
        assertThat(filteredSql).contains("ORDER BY p.display_name ASC , u.id ASC LIMIT ? OFFSET ?");
        assertThat(withFilter.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("role", "status", "pattern", "pattern", "pattern", "limit", "offset");
    }

    @Test
    void countQueryReusesTheSameWhereFragmentAndBindsNoLimit() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + ".countStudents");

        BoundSql boundSql = statement.getBoundSql(countParams("SUSPENDED", "%a%"));
        String sql = normalize(boundSql.getSql());

        assertThat(sql).isEqualTo("SELECT COUNT(*) AS total FROM users u "
                + "JOIN user_profiles p ON p.user_id = u.id "
                + "WHERE u.role = ? AND u.status = ? AND ( "
                + "LOWER(u.email) LIKE LOWER(?) ESCAPE '!' "
                + "OR LOWER(p.display_name) LIKE LOWER(?) ESCAPE '!' "
                + "OR LOWER(CONCAT(LEFT(u.email, 1), '***@', SUBSTRING_INDEX(u.email, '@', -1))) LIKE LOWER(?) ESCAPE '!' )");
        assertThat(sql).doesNotContain("LIMIT");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("role", "status", "pattern", "pattern", "pattern");
    }

    @Test
    void detailQueryCountsLiveFamiliesAndRestrictsToStudentRole() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + ".selectStudentById");

        Map<String, Object> params = new HashMap<>();
        params.put("id", STUDENT_ID);
        params.put("role", "STUDENT");
        params.put("now", Instant.parse("2026-12-24T00:00:00Z"));

        BoundSql boundSql = statement.getBoundSql(params);
        String sql = normalize(boundSql.getSql());

        assertThat(sql).contains("(SELECT COUNT(DISTINCT rt.family_id) FROM refresh_tokens rt "
                + "WHERE rt.user_id = u.id AND rt.revoked_at IS NULL AND rt.expires_at > ?) AS active_session_count");
        assertThat(sql).contains("WHERE u.id = ? AND u.role = ?");
        assertThat(sql).doesNotContain("*");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("now", "id", "role");
    }

    @Test
    void updateStatusIfExpectedIsSingleConditionalUpdateKeepingGuardInWhere() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + ".updateStatusIfExpected");

        Map<String, Object> params = new HashMap<>();
        params.put("id", STUDENT_ID);
        params.put("role", "STUDENT");
        params.put("targetStatus", "SUSPENDED");
        params.put("expectedStatus", "ACTIVE");
        params.put("updatedAt", Instant.parse("2026-12-24T00:00:00Z"));

        BoundSql boundSql = statement.getBoundSql(params);
        String sql = normalize(boundSql.getSql());

        assertThat(sql.toUpperCase(Locale.ROOT)).startsWith("UPDATE USERS");
        assertThat(sql.toUpperCase(Locale.ROOT)).doesNotContain("SELECT");
        assertThat(sql).isEqualTo("UPDATE users SET status = ?, updated_at = ? "
                + "WHERE id = ? AND role = ? AND status = ?");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("targetStatus", "updatedAt", "id", "role", "expectedStatus");
    }

    @Test
    void updateStatusIfDifferentExcludesAlreadyTargetRowsInSql() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement statement = configuration.getMappedStatement(NAMESPACE + ".updateStatusIfDifferent");

        Map<String, Object> params = new HashMap<>();
        params.put("id", STUDENT_ID);
        params.put("role", "STUDENT");
        params.put("targetStatus", "ACTIVE");
        params.put("updatedAt", Instant.parse("2026-12-24T00:00:00Z"));

        BoundSql boundSql = statement.getBoundSql(params);
        String sql = normalize(boundSql.getSql());

        assertThat(sql).isEqualTo("UPDATE users SET status = ?, updated_at = ? "
                + "WHERE id = ? AND role = ? AND status <> ?");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("targetStatus", "updatedAt", "id", "role", "targetStatus");
    }

    // --- helpers ---

    private static Map<String, Object> listParams(String status, String pattern, String sortKey, boolean descending) {
        Map<String, Object> params = new HashMap<>();
        params.put("role", "STUDENT");
        params.put("status", status);
        params.put("pattern", pattern);
        params.put("sortKey", sortKey);
        params.put("descending", descending);
        params.put("limit", 20);
        params.put("offset", 0L);
        return params;
    }

    private static Map<String, Object> countParams(String status, String pattern) {
        Map<String, Object> params = new HashMap<>();
        params.put("role", "STUDENT");
        params.put("status", status);
        params.put("pattern", pattern);
        return params;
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
