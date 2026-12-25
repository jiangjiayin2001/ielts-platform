package com.ielts.platform.business.identity.mapper;

import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.repository.IdentityUserRepository;
import com.ielts.platform.business.identity.repository.MyBatisIdentityUserRepository;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T14-1 real-MySQL integration probe for the native MyBatis identity slice (V10/V11).
 *
 * <p>Named {@code *Probe} on purpose so the default {@code mvnw verify} (surefire {@code *Test}
 * pattern) does not run it without a database; execute explicitly with
 * {@code -Dtest=UserMapperMySqlIntegrationProbe}. It is NOT disabled.
 *
 * <p>The full Spring context is started (web environment none), so a passing run also proves the
 * application boots with the MyBatis starter and that {@code mappers/identity/UserMapper.xml} is
 * loaded from the real classpath. Every row uses fixed probe UUIDs and
 * {@code mapper-probe-<uuid>@example.invalid} emails, and is deleted (profiles first, then users)
 * before and after each test; existing data is never truncated or touched.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class UserMapperMySqlIntegrationProbe {

    private static final String STATUS_ACTIVE = UserAccount.STATUS_ACTIVE;
    private static final String STATUS_SUSPENDED = "SUSPENDED";
    private static final String PROBE_PASSWORD_HASH =
            "$2a$12$probeonlyprobeonlyprobeonlyprobeonlyprobeonlyprobeonlyprobeonlypr";

    private static final String USER_MAPPER_NAMESPACE =
            "com.ielts.platform.business.identity.mapper.UserMapper";

    private static final UUID ID_MISSING = UUID.fromString("f14e0001-0000-4000-8000-000000000001");
    private static final UUID ID_ROUNDTRIP = UUID.fromString("f14e0001-0000-4000-8000-000000000002");
    private static final UUID ID_LAST_LOGIN = UUID.fromString("f14e0001-0000-4000-8000-000000000003");
    private static final UUID ID_STATUS = UUID.fromString("f14e0001-0000-4000-8000-000000000004");
    private static final UUID ID_DUPLICATE_EXISTING = UUID.fromString("f14e0001-0000-4000-8000-000000000005");
    private static final UUID ID_DUPLICATE_NEW = UUID.fromString("f14e0001-0000-4000-8000-000000000006");
    private static final UUID ID_TRANSACTION = UUID.fromString("f14e0001-0000-4000-8000-000000000007");

    private static final List<UUID> PROBE_IDS = List.of(
            ID_MISSING, ID_ROUNDTRIP, ID_LAST_LOGIN, ID_STATUS,
            ID_DUPLICATE_EXISTING, ID_DUPLICATE_NEW, ID_TRANSACTION
    );

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private IdentityUserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private org.apache.ibatis.session.SqlSessionFactory sqlSessionFactory;

    // 0. real application context: XML loaded into MyBatis configuration and repository bean is the MyBatis one

    @Test
    void contextLoadsMapperXmlAndWiresMyBatisRepository() {
        org.apache.ibatis.session.Configuration configuration = sqlSessionFactory.getConfiguration();

        for (String method : List.of(
                "selectById", "selectByEmail", "insert", "insertProfile", "updateLastLoginAt", "updateStatus")) {
            assertThat(configuration.hasStatement(USER_MAPPER_NAMESPACE + "." + method))
                    .as("MappedStatement %s.<method>", USER_MAPPER_NAMESPACE)
                    .isTrue();
        }
        assertThat(configuration.hasResultMap(USER_MAPPER_NAMESPACE + ".UserResultMap")).isTrue();
        assertThat(userRepository).isInstanceOf(MyBatisIdentityUserRepository.class);
    }

    @BeforeEach
    void removeStaleProbeRows() {
        deleteProbeRows();
    }

    @AfterEach
    void removeProbeRows() {
        deleteProbeRows();
    }

    private void deleteProbeRows() {
        for (UUID id : PROBE_IDS) {
            jdbcTemplate.update("DELETE FROM user_profiles WHERE user_id = ?", id.toString());
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", id.toString());
        }
    }

    // 1. missing lookups

    @Test
    void selectByIdAndSelectByEmailReturnNullForMissingRows() {
        String missingEmail = emailOf(ID_MISSING);

        assertThat(userMapper.selectById(ID_MISSING.toString())).isNull();
        assertThat(userMapper.selectByEmail(missingEmail)).isNull();

        assertThat(userRepository.findById(ID_MISSING)).isEmpty();
        assertThat(userRepository.findByEmail(missingEmail)).isEmpty();
    }

    // 2. insert round trip: 9 fields, camelCase / backticked timezone mapping, millisecond precision

    @Test
    void insertThenSelectByIdAndByEmailRoundTripAllNineFields() {
        Instant createdAt = Instant.parse("2026-12-24T08:15:30.123Z");
        UserAccount account = probeAccount(
                ID_ROUNDTRIP, "Probe Roundtrip", "America/New_York", "en-US", createdAt);

        UserAccount saved = userRepository.insert(account);
        assertThat(saved).isSameAs(account);

        UserAccount byId = userMapper.selectById(ID_ROUNDTRIP.toString());
        UserAccount byEmail = userMapper.selectByEmail(account.email());

        assertThat(byId).isNotNull();
        assertThat(byEmail).isNotNull();
        assertThat(byId).isEqualTo(account);
        assertThat(byEmail).isEqualTo(account);

        assertThat(byId.id()).isEqualTo(ID_ROUNDTRIP);
        assertThat(byId.email()).isEqualTo("mapper-probe-" + ID_ROUNDTRIP + "@example.invalid");
        assertThat(byId.passwordHash()).isEqualTo(PROBE_PASSWORD_HASH);
        assertThat(byId.role()).isEqualTo(UserRole.STUDENT);
        assertThat(byId.status()).isEqualTo(STATUS_ACTIVE);
        assertThat(byId.displayName()).isEqualTo("Probe Roundtrip");
        assertThat(byId.timezone()).isEqualTo("America/New_York");
        assertThat(byId.locale()).isEqualTo("en-US");
        assertThat(byId.createdAt()).isEqualTo(createdAt);

        // Raw JDBC read-back: backticked `timezone` column and UTC wall-clock storage at ms precision.
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT u.role, u.status, p.display_name, p.`timezone`, p.locale, p.created_at AS profile_created_at, u.created_at AS user_created_at, u.updated_at AS user_updated_at "
                        + "FROM users u JOIN user_profiles p ON p.user_id = u.id WHERE u.id = ?",
                ID_ROUNDTRIP.toString());
        assertThat(row.get("role")).isEqualTo("STUDENT");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat(row.get("display_name")).isEqualTo("Probe Roundtrip");
        assertThat(row.get("timezone")).isEqualTo("America/New_York");
        assertThat(row.get("locale")).isEqualTo("en-US");

        LocalDateTime expectedUtc = LocalDateTime.ofInstant(createdAt, ZoneOffset.UTC);
        assertThat(utcDateTime("SELECT created_at FROM users WHERE id = ?", ID_ROUNDTRIP)).isEqualTo(expectedUtc);
        assertThat(utcDateTime("SELECT created_at FROM user_profiles WHERE user_id = ?", ID_ROUNDTRIP)).isEqualTo(expectedUtc);
        assertThat(utcDateTime("SELECT updated_at FROM users WHERE id = ?", ID_ROUNDTRIP)).isEqualTo(expectedUtc);
    }

    // 3. updateLastLoginAt

    @Test
    void updateLastLoginAtReturnsOneAndPersistsTheInstantAtMillisecondPrecision() {
        Instant createdAt = Instant.parse("2026-12-24T08:00:00.000Z");
        userRepository.insert(probeAccount(ID_LAST_LOGIN, "Probe Login", "Asia/Shanghai", "zh-CN", createdAt));

        Instant lastLoginAt = Instant.parse("2026-12-24T09:45:12.345Z");
        int updated = userMapper.updateLastLoginAt(ID_LAST_LOGIN.toString(), lastLoginAt);

        assertThat(updated).isEqualTo(1);
        LocalDateTime stored = utcDateTime("SELECT last_login_at FROM users WHERE id = ?", ID_LAST_LOGIN);
        assertThat(stored).isEqualTo(LocalDateTime.ofInstant(lastLoginAt, ZoneOffset.UTC));

        // Unknown id affects no row and does not throw.
        assertThat(userMapper.updateLastLoginAt(ID_MISSING.toString(), lastLoginAt)).isZero();
    }

    // 4. conditional updateStatus: hit (1 row) then stale expected status (0 rows)

    @Test
    void updateStatusHitsOnceThenReturnsZeroWhenExpectedStatusNoLongerMatches() {
        Instant createdAt = Instant.parse("2026-12-24T08:00:00.000Z");
        userRepository.insert(probeAccount(ID_STATUS, "Probe Status", "Asia/Shanghai", "zh-CN", createdAt));
        assertThat(statusOf(ID_STATUS)).isEqualTo(STATUS_ACTIVE);

        Instant firstChange = Instant.parse("2026-12-24T10:00:00.111Z");
        int first = userMapper.updateStatus(ID_STATUS.toString(), STATUS_ACTIVE, STATUS_SUSPENDED, firstChange);

        assertThat(first).isEqualTo(1);
        assertThat(statusOf(ID_STATUS)).isEqualTo(STATUS_SUSPENDED);
        assertThat(utcDateTime("SELECT updated_at FROM users WHERE id = ?", ID_STATUS))
                .isEqualTo(LocalDateTime.ofInstant(firstChange, ZoneOffset.UTC));

        Instant secondAttempt = Instant.parse("2026-12-24T10:05:00.222Z");
        int second = userMapper.updateStatus(ID_STATUS.toString(), STATUS_ACTIVE, STATUS_SUSPENDED, secondAttempt);

        assertThat(second).isZero();
        assertThat(statusOf(ID_STATUS)).isEqualTo(STATUS_SUSPENDED);
        assertThat(utcDateTime("SELECT updated_at FROM users WHERE id = ?", ID_STATUS))
                .isEqualTo(LocalDateTime.ofInstant(firstChange, ZoneOffset.UTC));
    }

    // 5. unique email conflict is translated to Spring's DuplicateKeyException

    @Test
    void duplicateEmailInsertThrowsDuplicateKeyExceptionAndLeavesNoPartialProfile() {
        Instant createdAt = Instant.parse("2026-12-24T11:00:00.000Z");
        UserAccount existing = probeAccount(ID_DUPLICATE_EXISTING, "Probe Dup Existing", "Asia/Shanghai", "zh-CN", createdAt);
        userRepository.insert(existing);

        UserAccount sameEmailDifferentId = new UserAccount(
                ID_DUPLICATE_NEW,
                existing.email(),
                PROBE_PASSWORD_HASH,
                UserRole.STUDENT,
                STATUS_ACTIVE,
                "Probe Dup New",
                "Asia/Shanghai",
                "zh-CN",
                createdAt,
                false,
                0,
                null,
                null
        );

        assertThatThrownBy(() -> userRepository.insert(sameEmailDifferentId))
                .isInstanceOf(DuplicateKeyException.class);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email = ?", Integer.class, existing.email())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, ID_DUPLICATE_NEW.toString())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Integer.class, ID_DUPLICATE_NEW.toString())).isZero();

        // The same translation applies when the mapper is invoked directly (no repository proxy).
        assertThatThrownBy(() -> userMapper.insert(sameEmailDifferentId))
                .isInstanceOf(DuplicateKeyException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Integer.class, ID_DUPLICATE_NEW.toString())).isZero();
    }

    // 6. SqlSessionTemplate participates in DataSourceTransactionManager (same connection + rollback)

    @Test
    void mapperAndJdbcTemplateShareTheTransactionAndRollbackRemovesBothRows() {
        Instant createdAt = Instant.parse("2026-12-24T12:00:00.000Z");
        UserAccount account = probeAccount(ID_TRANSACTION, "Probe Transaction", "Asia/Shanghai", "zh-CN", createdAt);
        String id = ID_TRANSACTION.toString();
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();

            // Repository insert (@Transactional REQUIRED) joins the outer transaction.
            UserAccount inserted = userRepository.insert(account);
            assertThat(inserted).isSameAs(account);

            // Uncommitted rows are visible on the same connection through both JdbcTemplate and MyBatis.
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, id)).isEqualTo(1);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Integer.class, id)).isEqualTo(1);
            assertThat(userMapper.selectById(id)).isEqualTo(account);
            assertThat(userMapper.selectByEmail(account.email())).isEqualTo(account);

            // A further MyBatis write in the same transaction (same connection) is rolled back too.
            assertThat(userMapper.updateLastLoginAt(id, createdAt.plusSeconds(60))).isEqualTo(1);

            throw new IllegalStateException("force rollback");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("force rollback");

        // After rollback nothing remains: neither the users row, the profile row, nor the update.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = ?", Integer.class, id)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Integer.class, id)).isZero();
        assertThat(userMapper.selectById(id)).isNull();
    }

    // --- helpers ---

    private static UserAccount probeAccount(
            UUID id, String displayName, String timezone, String locale, Instant createdAt) {
        return new UserAccount(
                id,
                emailOf(id),
                PROBE_PASSWORD_HASH,
                UserRole.STUDENT,
                STATUS_ACTIVE,
                displayName,
                timezone,
                locale,
                createdAt,
                false,
                0,
                null,
                null
        );
    }

    private static String emailOf(UUID id) {
        return "mapper-probe-" + id + "@example.invalid";
    }

    private String statusOf(UUID id) {
        return jdbcTemplate.queryForObject("SELECT status FROM users WHERE id = ?", String.class, id.toString());
    }

    /**
     * Reads a DATETIME(3) column as the UTC wall-clock value it stores. LocalDateTime mapping performs
     * no JVM time-zone conversion, so this asserts timezone-independent UTC storage.
     */
    private LocalDateTime utcDateTime(String sql, UUID id) {
        return jdbcTemplate.queryForObject(sql, LocalDateTime.class, id.toString());
    }
}
