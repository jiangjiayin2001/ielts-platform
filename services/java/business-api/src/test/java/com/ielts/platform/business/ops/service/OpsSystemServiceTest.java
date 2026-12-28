package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.asset.config.StorageProperties;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.ops.domain.OpsDomainCountsRow;
import com.ielts.platform.business.ops.domain.OpsStorageKindRow;
import com.ielts.platform.business.ops.domain.OpsTableSizeRow;
import com.ielts.platform.business.ops.dto.OpsDependencyDto;
import com.ielts.platform.business.ops.dto.OpsSystemDto;
import com.ielts.platform.business.ops.repository.OpsSystemRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisServerCommands;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Service rules of the T98 system and capacity snapshot. */
class OpsSystemServiceTest {

    private static final UUID ACTOR_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");

    @TempDir
    Path storageRoot;

    private OpsSystemRepository repository;
    private RedisConnectionFactory redisConnectionFactory;
    private OpsAiProbe aiProbe;
    private OpsSystemService service;

    @BeforeEach
    void setUp() {
        repository = mock(OpsSystemRepository.class);
        redisConnectionFactory = mock(RedisConnectionFactory.class);
        aiProbe = mock(OpsAiProbe.class);
        StorageProperties storageProperties = new StorageProperties();
        storageProperties.setRoot(storageRoot.toString());
        service = new OpsSystemService(
                repository, mock(DataSource.class), redisConnectionFactory, storageProperties, aiProbe);
        authenticateOps();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("a healthy snapshot reports runtime, storage, database, cache, dependency and counts")
    void healthySnapshot() throws Exception {
        Files.writeString(storageRoot.resolve("sample.svg"), "<svg/>", StandardCharsets.UTF_8);
        when(repository.selectDatabaseVersion()).thenReturn("8.4.3");
        when(repository.selectSchemaVersion()).thenReturn("41");
        when(repository.selectDatabaseBytes()).thenReturn(12_345_678L);
        when(repository.selectTableSizes(8)).thenReturn(List.of(
                new OpsTableSizeRow("vocab_book_words", 10_305L, 13_330_000L, 20L)));
        when(repository.selectUserCountsByRole())
                .thenReturn(Map.of("STUDENT", 51L, "ADMIN", 2L, "OPS", 1L));
        when(repository.selectDomainCounts())
                .thenReturn(new OpsDomainCountsRow(28L, 100L, 3L, 4_612L, 0L, 1_626L, 7_091L));
        when(repository.selectStorageUsageByKind())
                .thenReturn(List.of(new OpsStorageKindRow("IMAGE", 2L, 4_096L)));
        stubRedis("8.2.12", "1048576", "0", "5", "90", "10", 12L);
        when(aiProbe.probe())
                .thenReturn(new OpsDependencyDto("ai-service", "UP", 12L, "健康检查通过，耗时 12ms"));

        OpsSystemDto system = service.getSystem();

        assertThat(system.generatedAt()).endsWith("Z");
        assertThat(system.runtime().javaVersion()).isNotBlank();
        assertThat(system.runtime().processors()).isPositive();
        assertThat(system.runtime().heapMaxBytes()).isPositive();
        assertThat(system.runtime().uptimeSeconds()).isNotNegative();
        assertThat(system.runtime().startedAt()).endsWith("Z");
        assertThat(system.storage().root()).isEqualTo(storageRoot.toAbsolutePath().normalize().toString());
        assertThat(system.storage().files()).isEqualTo(1L);
        assertThat(system.storage().bytes()).isPositive();
        assertThat(system.storage().truncated()).isFalse();
        assertThat(system.storage().diskTotalBytes()).isPositive();
        assertThat(system.storage().kinds()).singleElement()
                .satisfies(kind -> {
                    assertThat(kind.kind()).isEqualTo("IMAGE");
                    assertThat(kind.files()).isEqualTo(2L);
                });
        assertThat(system.database().version()).isEqualTo("8.4.3");
        assertThat(system.database().schemaVersion()).isEqualTo("41");
        assertThat(system.database().totalBytes()).isEqualTo(12_345_678L);
        assertThat(system.database().pool()).isNull();
        assertThat(system.database().tables()).singleElement()
                .satisfies(table -> assertThat(table.table()).isEqualTo("vocab_book_words"));
        assertThat(system.redis().status()).isEqualTo("UP");
        assertThat(system.redis().version()).isEqualTo("8.2.12");
        assertThat(system.redis().keys()).isEqualTo(12L);
        assertThat(system.redis().hitRate()).isEqualTo(0.9d);
        assertThat(system.redis().maxMemoryBytes()).isNull();
        assertThat(system.dependencies()).singleElement()
                .satisfies(dependency -> assertThat(dependency.status()).isEqualTo("UP"));
        assertThat(system.counts().students()).isEqualTo(51L);
        assertThat(system.counts().admins()).isEqualTo(2L);
        assertThat(system.counts().ops()).isEqualTo(1L);
        assertThat(system.counts().users()).isEqualTo(54L);
        assertThat(system.counts().questionSets()).isEqualTo(28L);
        assertThat(system.counts().papers()).isEqualTo(3L);
        assertThat(system.counts().vocabWords()).isEqualTo(4_612L);
        assertThat(system.counts().opsEvents()).isEqualTo(7_091L);
        assertThat(system.counts().assets()).isZero();
    }

    @Test
    @DisplayName("failing probes degrade only their own section and the snapshot still answers")
    void failingProbesDegradeOwnSection() {
        when(repository.selectDatabaseVersion()).thenThrow(new IllegalStateException("db down"));
        when(repository.selectSchemaVersion()).thenThrow(new IllegalStateException("db down"));
        when(repository.selectDatabaseBytes()).thenThrow(new IllegalStateException("db down"));
        when(repository.selectTableSizes(8)).thenThrow(new IllegalStateException("db down"));
        when(repository.selectUserCountsByRole()).thenThrow(new IllegalStateException("db down"));
        when(repository.selectDomainCounts()).thenThrow(new IllegalStateException("db down"));
        when(repository.selectStorageUsageByKind()).thenThrow(new IllegalStateException("db down"));
        when(redisConnectionFactory.getConnection()).thenThrow(new IllegalStateException("redis down"));
        when(aiProbe.probe()).thenThrow(new IllegalStateException("ai down"));

        OpsSystemDto system = service.getSystem();

        assertThat(system.database().version()).isNull();
        assertThat(system.database().schemaVersion()).isNull();
        assertThat(system.database().totalBytes()).isZero();
        assertThat(system.database().tables()).isEmpty();
        assertThat(system.storage().kinds()).isEmpty();
        assertThat(system.redis().status()).isEqualTo("DOWN");
        assertThat(system.redis().detail()).isEqualTo("IllegalStateException");
        assertThat(system.redis().version()).isNull();
        assertThat(system.dependencies()).singleElement()
                .satisfies(dependency -> {
                    assertThat(dependency.status()).isEqualTo("DOWN");
                    assertThat(dependency.detail()).isEqualTo("IllegalStateException");
                });
        assertThat(system.counts().students()).isZero();
        assertThat(system.counts().users()).isZero();
    }

    private void stubRedis(
            String version,
            String usedMemory,
            String maxMemory,
            String clients,
            String hits,
            String misses,
            long keys
    ) {
        Properties info = new Properties();
        info.setProperty("redis_version", version);
        info.setProperty("used_memory", usedMemory);
        info.setProperty("maxmemory", maxMemory);
        info.setProperty("connected_clients", clients);
        info.setProperty("keyspace_hits", hits);
        info.setProperty("keyspace_misses", misses);
        RedisServerCommands commands = mock(RedisServerCommands.class);
        when(commands.info()).thenReturn(info);
        when(commands.dbSize()).thenReturn(keys);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.serverCommands()).thenReturn(commands);
        when(redisConnectionFactory.getConnection()).thenReturn(connection);
    }

    private static void authenticateOps() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ACTOR_ID.toString())
                .claim("role", "OPS")
                .issuedAt(Instant.parse("2026-12-25T00:00:00Z"))
                .expiresAt(Instant.parse("2026-12-25T02:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.OPS)))));
    }
}
