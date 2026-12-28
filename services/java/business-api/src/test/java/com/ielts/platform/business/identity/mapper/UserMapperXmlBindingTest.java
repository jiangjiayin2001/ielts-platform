package com.ielts.platform.business.identity.mapper;

import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.security.UserRole;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T14-1 (ADR 0006) verify-phase guard: proves that the real Spring context parses
 * {@code classpath:mappers/identity/UserMapper.xml} into the MyBatis {@link Configuration} and that
 * the XML obeys the persistence red lines (no {@code ${}}, no wildcard projection, exact namespace,
 * shared column list + resultMap, conditional UPDATE with the expected status in WHERE).
 *
 * <p>The context starts without opening a MySQL connection (Hikari is lazy), mirroring the other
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
class UserMapperXmlBindingTest {

    private static final String NAMESPACE = "com.ielts.platform.business.identity.mapper.UserMapper";
    private static final String MAPPER_XML = "mappers/identity/UserMapper.xml";
    private static final Pattern SELECT_STAR = Pattern.compile("(?i)\\bSELECT\\s+\\*");

    @Autowired
    private SqlSessionFactory sqlSessionFactory;

    // --- MyBatis configuration really loaded the XML ---

    @Test
    void allMapperStatementsAreRegisteredFromXmlWithExpectedCommandTypes() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        assertThat(configuration.hasStatement(NAMESPACE + ".selectById")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".selectByEmail")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".insert")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".insertProfile")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".updateLastLoginAt")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".updateStatus")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".incrementFailedLogin")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".lockAccount")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".unlockAccount")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".resetFailedLogin")).isTrue();
        assertThat(configuration.hasStatement(NAMESPACE + ".updatePassword")).isTrue();

        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectById").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".selectByEmail").getSqlCommandType())
                .isEqualTo(SqlCommandType.SELECT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".insert").getSqlCommandType())
                .isEqualTo(SqlCommandType.INSERT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".insertProfile").getSqlCommandType())
                .isEqualTo(SqlCommandType.INSERT);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".updateLastLoginAt").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        assertThat(configuration.getMappedStatement(NAMESPACE + ".updateStatus").getSqlCommandType())
                .isEqualTo(SqlCommandType.UPDATE);
        for (String write : new String[]{
                "incrementFailedLogin", "lockAccount", "unlockAccount", "resetFailedLogin", "updatePassword"}) {
            assertThat(configuration.getMappedStatement(NAMESPACE + "." + write).getSqlCommandType())
                    .isEqualTo(SqlCommandType.UPDATE);
        }

        // application.yml mybatis.configuration.map-underscore-to-camel-case is bound.
        assertThat(configuration.isMapUnderscoreToCamelCase()).isTrue();
        assertThat(configuration.getEnvironment()).isNotNull();
    }

    @Test
    void userResultMapIsRegisteredForUserAccount() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        String resultMapId = NAMESPACE + ".UserResultMap";

        assertThat(configuration.hasResultMap(resultMapId)).isTrue();

        ResultMap resultMap = configuration.getResultMap(resultMapId);
        assertThat(resultMap.getType()).isEqualTo(UserAccount.class);
        assertThat(resultMap.getConstructorResultMappings()).hasSize(13);
        assertThat(resultMap.getConstructorResultMappings())
                .extracting("property")
                .containsExactly(
                        "id", "email", "passwordHash", "role", "status",
                        "displayName", "timezone", "locale", "createdAt",
                        "mustChangePassword", "failedLoginCount", "lockedUntil", "passwordChangedAt"
                );

        MappedStatement selectById = configuration.getMappedStatement(NAMESPACE + ".selectById");
        assertThat(selectById.getResultMaps()).hasSize(1);
        assertThat(selectById.getResultMaps().get(0).getId()).isEqualTo(resultMapId);

        MappedStatement selectByEmail = configuration.getMappedStatement(NAMESPACE + ".selectByEmail");
        assertThat(selectByEmail.getResultMaps()).hasSize(1);
        assertThat(selectByEmail.getResultMaps().get(0).getId()).isEqualTo(resultMapId);
    }

    // --- static XML red lines (raw classpath text) ---

    @Test
    void xmlTextFollowsNamingAndInjectionRedLines() throws IOException {
        String xml = mapperXml();
        String lowerCaseXml = xml.toLowerCase(Locale.ROOT);

        Matcher namespaceMatcher = Pattern.compile("<mapper\\s+namespace=\"([^\"]+)\"").matcher(xml);
        assertThat(namespaceMatcher.find()).isTrue();
        assertThat(namespaceMatcher.group(1)).isEqualTo(NAMESPACE);

        assertThat(xml).doesNotContain("${");
        assertThat(SELECT_STAR.matcher(xml).find()).isFalse();
        assertThat(lowerCaseXml).doesNotContain("select *");

        assertThat(xml).contains("<sql id=\"Base_Column_List\">");
        assertThat(xml).contains("<resultMap id=\"UserResultMap\"");
        assertThat(xml).contains("type=\"com.ielts.platform.business.identity.domain.UserAccount\"");
        assertThat(xml).contains("<include refid=\"Base_Column_List\"/>");

        // Base column list enumerates every column explicitly, including the reserved word timezone.
        String baseColumns = xml.substring(
                xml.indexOf("<sql id=\"Base_Column_List\">"),
                xml.indexOf("</sql>")
        );
        assertThat(baseColumns).contains(
                "u.id, u.email, u.password_hash, u.role, u.status",
                "p.display_name, p.`timezone`, p.locale, u.created_at",
                "u.must_change_password, u.failed_login_count, u.locked_until, u.password_changed_at"
        );

        // Conditional UPDATE: SET comes before WHERE, the expected status is bound in WHERE.
        assertThat(Pattern.compile("(?i)\\bSELECT\\s+[^\\n]*\\*").matcher(xml).find()).isFalse();
    }

    // --- bound SQL produced by MyBatis (what actually reaches JDBC) ---

    @Test
    void selectStatementsUseExplicitColumnsAndExactWhereClause() {
        Configuration configuration = sqlSessionFactory.getConfiguration();

        Map<String, Object> byIdParams = new HashMap<>();
        byIdParams.put("id", "00000000-0000-4000-8000-000000000001");
        BoundSql selectById = configuration.getMappedStatement(NAMESPACE + ".selectById").getBoundSql(byIdParams);
        String selectByIdSql = normalize(selectById.getSql());
        assertThat(selectByIdSql)
                .contains("SELECT u.id, u.email, u.password_hash, u.role, u.status, "
                        + "p.display_name, p.`timezone`, p.locale, u.created_at, "
                        + "u.must_change_password, u.failed_login_count, u.locked_until, "
                        + "u.password_changed_at "
                        + "FROM users u JOIN user_profiles p ON p.user_id = u.id "
                        + "WHERE u.id = ?");
        assertThat(selectByIdSql).doesNotContain("*");
        assertThat(selectById.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("id");

        Map<String, Object> byEmailParams = new HashMap<>();
        byEmailParams.put("email", "learner@example.com");
        BoundSql selectByEmail = configuration.getMappedStatement(NAMESPACE + ".selectByEmail")
                .getBoundSql(byEmailParams);
        String selectByEmailSql = normalize(selectByEmail.getSql());
        assertThat(selectByEmailSql).endsWith("WHERE u.email = ?");
        assertThat(selectByEmailSql).doesNotContain("*");
        assertThat(selectByEmail.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("email");
    }

    @Test
    void insertStatementsBindEveryColumnExplicitly() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        UserAccount account = new UserAccount(
                java.util.UUID.fromString("00000000-0000-4000-8000-000000000001"),
                "learner@example.com",
                "$2a$12$placeholderplaceholderplaceholderplaceholderplaceholderplaceholder",
                UserRole.STUDENT,
                UserAccount.STATUS_ACTIVE,
                "Learner",
                "Asia/Shanghai",
                "zh-CN",
                Instant.parse("2026-12-24T00:00:00Z"),
                false,
                0,
                null,
                null
        );

        BoundSql insert = configuration.getMappedStatement(NAMESPACE + ".insert").getBoundSql(account);
        String insertSql = normalize(insert.getSql());
        assertThat(insertSql).contains(
                "INSERT INTO users (id, email, password_hash, role, status, created_at, updated_at)");
        assertThat(insert.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("id", "email", "passwordHash", "role", "status", "createdAt", "createdAt");

        BoundSql insertProfile = configuration.getMappedStatement(NAMESPACE + ".insertProfile")
                .getBoundSql(account);
        String insertProfileSql = normalize(insertProfile.getSql());
        assertThat(insertProfileSql).contains(
                "INSERT INTO user_profiles (user_id, display_name, `timezone`, locale, created_at, updated_at)");
        assertThat(insertProfile.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("id", "displayName", "timezone", "locale", "createdAt", "createdAt");
    }

    @Test
    void updateStatusIsSingleConditionalUpdateWithExpectedStatusInWhereClause() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        MappedStatement updateStatus = configuration.getMappedStatement(NAMESPACE + ".updateStatus");
        assertThat(updateStatus.getSqlCommandType()).isEqualTo(SqlCommandType.UPDATE);

        Map<String, Object> params = new HashMap<>();
        params.put("id", "00000000-0000-4000-8000-000000000001");
        params.put("expectedStatus", "ACTIVE");
        params.put("targetStatus", "SUSPENDED");
        params.put("updatedAt", Instant.parse("2026-12-24T00:00:00Z"));

        BoundSql boundSql = updateStatus.getBoundSql(params);
        String sql = normalize(boundSql.getSql());

        // One statement, one UPDATE, no SELECT, expected status only in WHERE.
        assertThat(sql.toUpperCase(Locale.ROOT)).startsWith("UPDATE USERS");
        assertThat(sql.toUpperCase(Locale.ROOT)).doesNotContain("SELECT");
        assertThat(sql).isEqualTo(
                "UPDATE users SET status = ?, updated_at = ? WHERE id = ? AND status = ?");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("targetStatus", "updatedAt", "id", "expectedStatus");
    }

    @Test
    void updateLastLoginAtUpdatesSingleColumnAndBindsIdAndInstant() {
        Configuration configuration = sqlSessionFactory.getConfiguration();
        Map<String, Object> params = new HashMap<>();
        params.put("id", "00000000-0000-4000-8000-000000000001");
        params.put("lastLoginAt", Instant.parse("2026-12-24T00:00:00Z"));

        BoundSql boundSql = configuration.getMappedStatement(NAMESPACE + ".updateLastLoginAt")
                .getBoundSql(params);
        String sql = normalize(boundSql.getSql());

        assertThat(sql).isEqualTo("UPDATE users SET last_login_at = ? WHERE id = ?");
        assertThat(boundSql.getParameterMappings())
                .extracting(ParameterMapping::getProperty)
                .containsExactly("lastLoginAt", "id");
    }

    // --- helpers ---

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
