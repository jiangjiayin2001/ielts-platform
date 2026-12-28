package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.asset.config.StorageProperties;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.ops.domain.OpsDomainCountsRow;
import com.ielts.platform.business.ops.domain.OpsStorageKindRow;
import com.ielts.platform.business.ops.domain.OpsTableSizeRow;
import com.ielts.platform.business.ops.dto.OpsDataCountsDto;
import com.ielts.platform.business.ops.dto.OpsDatabaseDto;
import com.ielts.platform.business.ops.dto.OpsDatabasePoolDto;
import com.ielts.platform.business.ops.dto.OpsDependencyDto;
import com.ielts.platform.business.ops.dto.OpsRedisDto;
import com.ielts.platform.business.ops.dto.OpsRuntimeDto;
import com.ielts.platform.business.ops.dto.OpsStorageDto;
import com.ielts.platform.business.ops.dto.OpsStorageKindDto;
import com.ielts.platform.business.ops.dto.OpsSystemDto;
import com.ielts.platform.business.ops.dto.OpsTableSizeDto;
import com.ielts.platform.business.ops.repository.OpsSystemRepository;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;
import java.lang.management.ThreadMXBean;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

/**
 * System and capacity snapshot of the Business API (T98).
 *
 * <p>Every section is probed independently and wrapped in try/catch, so one failing probe
 * degrades only its own block (numeric values become 0/null, tables/lists become empty) and the
 * endpoint still answers 200. No section exposes connection strings, secrets or file contents;
 * the storage root is the only path shown and it is the operator-configured upload root.
 */
@Service
public class OpsSystemService {

    private static final String STATUS_UP = "UP";
    private static final String STATUS_DOWN = "DOWN";
    private static final int MAX_TABLES = 8;
    private static final int MAX_SCAN_FILES = 20_000;
    private static final int MAX_WALK_DEPTH = 4;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final OpsSystemRepository repository;
    private final DataSource dataSource;
    private final RedisConnectionFactory redisConnectionFactory;
    private final StorageProperties storageProperties;
    private final OpsAiProbe aiProbe;

    public OpsSystemService(
            OpsSystemRepository repository,
            DataSource dataSource,
            RedisConnectionFactory redisConnectionFactory,
            StorageProperties storageProperties,
            OpsAiProbe aiProbe
    ) {
        this.repository = repository;
        this.dataSource = dataSource;
        this.redisConnectionFactory = redisConnectionFactory;
        this.storageProperties = storageProperties;
        this.aiProbe = aiProbe;
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsSystemDto getSystem() {
        CurrentUser.requireOps();
        Instant now = Instant.now();
        return new OpsSystemDto(
                UTC_SECONDS.format(now),
                runtime(),
                storage(),
                database(),
                redis(),
                List.of(probeAi()),
                counts()
        );
    }

    // --- runtime ---

    private static OpsRuntimeDto runtime() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memory.getHeapMemoryUsage();
        MemoryUsage nonHeap = memory.getNonHeapMemoryUsage();
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        double load = os.getSystemLoadAverage();
        Instant startedAt = Instant.ofEpochMilli(runtime.getStartTime());
        return new OpsRuntimeDto(
                firstNonBlank(System.getenv("APP_VERSION"), implementationVersion(OpsSystemService.class), "unknown"),
                System.getProperty("java.version"),
                System.getProperty("java.vendor"),
                implementationVersion(org.springframework.boot.SpringApplication.class),
                UTC_SECONDS.format(startedAt),
                Math.max(0L, runtime.getUptime() / 1000L),
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(),
                heap.getUsed(),
                heap.getMax() < 0 ? 0L : heap.getMax(),
                nonHeap.getUsed(),
                threads.getThreadCount(),
                threads.getPeakThreadCount(),
                load < 0 ? null : load
        );
    }

    private static String implementationVersion(Class<?> type) {
        Package pkg = type.getPackage();
        if (pkg == null) {
            return null;
        }
        String version = pkg.getImplementationVersion();
        return version == null || version.isBlank() ? null : version;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    // --- storage ---

    private OpsStorageDto storage() {
        Path root = storageProperties.rootPath();
        long files = 0L;
        long bytes = 0L;
        boolean truncated = false;
        if (Files.isDirectory(root)) {
            try (Stream<Path> stream = Files.walk(root, MAX_WALK_DEPTH)) {
                for (Path path : (Iterable<Path>) stream::iterator) {
                    if (Files.isRegularFile(path)) {
                        files++;
                        if (files > MAX_SCAN_FILES) {
                            truncated = true;
                            files = MAX_SCAN_FILES;
                            break;
                        }
                        try {
                            bytes += Files.size(path);
                        } catch (IOException ignored) {
                            // A file disappearing between list and stat is not a failure.
                        }
                    }
                }
            } catch (IOException | RuntimeException ex) {
                truncated = true;
            }
        }
        Long diskTotal = null;
        Long diskFree = null;
        try {
            Path probe = root;
            while (probe != null && !Files.exists(probe)) {
                probe = probe.getParent();
            }
            if (probe != null) {
                FileStore store = Files.getFileStore(probe);
                diskTotal = store.getTotalSpace();
                diskFree = store.getUsableSpace();
            }
        } catch (IOException | RuntimeException ignored) {
            // Disk facts are best-effort; the section still reports file counts.
        }
        return new OpsStorageDto(
                root.toString(), files, bytes, truncated, diskTotal, diskFree, kinds());
    }

    private List<OpsStorageKindDto> kinds() {
        try {
            List<OpsStorageKindRow> rows = repository.selectStorageUsageByKind();
            if (rows == null) {
                return List.of();
            }
            List<OpsStorageKindDto> items = new ArrayList<>(rows.size());
            for (OpsStorageKindRow row : rows) {
                if (row != null) {
                    items.add(new OpsStorageKindDto(row.kind(), row.files(), row.bytes()));
                }
            }
            return List.copyOf(items);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    // --- database ---

    private OpsDatabaseDto database() {
        String version = null;
        String schemaVersion = null;
        long totalBytes = 0L;
        List<OpsTableSizeDto> tables = List.of();
        try {
            version = repository.selectDatabaseVersion();
        } catch (RuntimeException ignored) {
            // Degraded: version stays null.
        }
        try {
            schemaVersion = repository.selectSchemaVersion();
        } catch (RuntimeException ignored) {
            // Degraded: schema version stays null.
        }
        try {
            totalBytes = repository.selectDatabaseBytes();
        } catch (RuntimeException ignored) {
            // Degraded: size stays 0.
        }
        try {
            List<OpsTableSizeRow> rows = repository.selectTableSizes(MAX_TABLES);
            if (rows != null) {
                List<OpsTableSizeDto> items = new ArrayList<>(rows.size());
                for (OpsTableSizeRow row : rows) {
                    if (row != null) {
                        items.add(new OpsTableSizeDto(
                                row.table(), row.rows(), row.dataBytes(), row.indexBytes()));
                    }
                }
                tables = List.copyOf(items);
            }
        } catch (RuntimeException ignored) {
            // Degraded: no table list.
        }
        return new OpsDatabaseDto(version, schemaVersion, totalBytes, pool(), tables);
    }

    private OpsDatabasePoolDto pool() {
        try {
            if (dataSource instanceof HikariDataSource hikari) {
                HikariPoolMXBean pool = hikari.getHikariPoolMXBean();
                if (pool != null) {
                    return new OpsDatabasePoolDto(
                            pool.getActiveConnections(),
                            pool.getIdleConnections(),
                            pool.getTotalConnections(),
                            hikari.getMaximumPoolSize(),
                            pool.getThreadsAwaitingConnection());
                }
            }
        } catch (RuntimeException ignored) {
            // A non-Hikari or shutting-down pool simply reports no pool counters.
        }
        return null;
    }

    // --- cache ---

    private OpsRedisDto redis() {
        try (RedisConnection connection = redisConnectionFactory.getConnection()) {
            Properties info = connection.serverCommands().info();
            Long keys = connection.serverCommands().dbSize();
            Long usedMemory = longProperty(info, "used_memory");
            Long maxMemory = longProperty(info, "maxmemory");
            Long hits = longProperty(info, "keyspace_hits");
            Long misses = longProperty(info, "keyspace_misses");
            Double hitRate = null;
            if (hits != null && misses != null && hits + misses > 0) {
                hitRate = Math.round((double) hits / (hits + misses) * 10_000d) / 10_000d;
            }
            return new OpsRedisDto(
                    STATUS_UP,
                    "缓存连接正常",
                    stringProperty(info, "redis_version"),
                    usedMemory,
                    maxMemory == null || maxMemory == 0L ? null : maxMemory,
                    keys,
                    hitRate,
                    intProperty(info, "connected_clients")
            );
        } catch (RuntimeException ex) {
            return new OpsRedisDto(
                    STATUS_DOWN, ex.getClass().getSimpleName(), null, null, null, null, null, null);
        }
    }

    private static String stringProperty(Properties info, String key) {
        if (info == null) {
            return null;
        }
        String value = info.getProperty(key);
        return value == null || value.isBlank() ? null : value;
    }

    private static Long longProperty(Properties info, String key) {
        String value = stringProperty(info, key);
        if (value == null) {
            return null;
        }
        try {
            return Long.parseLong(value.strip());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer intProperty(Properties info, String key) {
        Long value = longProperty(info, key);
        if (value == null || value > Integer.MAX_VALUE || value < Integer.MIN_VALUE) {
            return null;
        }
        return value.intValue();
    }

    // --- dependency ---

    private OpsDependencyDto probeAi() {
        try {
            OpsDependencyDto probe = aiProbe.probe();
            return probe == null
                    ? new OpsDependencyDto("ai-service", STATUS_DOWN, 0L, "探测未返回结果")
                    : probe;
        } catch (RuntimeException ex) {
            return new OpsDependencyDto(
                    "ai-service", STATUS_DOWN, 0L, ex.getClass().getSimpleName());
        }
    }

    // --- data volume ---

    private OpsDataCountsDto counts() {
        long students = 0L;
        long admins = 0L;
        long ops = 0L;
        try {
            Map<String, Long> roles = repository.selectUserCountsByRole();
            if (roles != null) {
                students = roles.getOrDefault("STUDENT", 0L);
                admins = roles.getOrDefault("ADMIN", 0L);
                ops = roles.getOrDefault("OPS", 0L);
            }
        } catch (RuntimeException ignored) {
            // Degraded: role counts stay 0.
        }
        long questionSets = 0L;
        long questions = 0L;
        long papers = 0L;
        long vocabWords = 0L;
        long assets = 0L;
        long auditLogs = 0L;
        long opsEvents = 0L;
        try {
            OpsDomainCountsRow row = repository.selectDomainCounts();
            if (row != null) {
                questionSets = row.questionSets();
                questions = row.questions();
                papers = row.papers();
                vocabWords = row.vocabWords();
                assets = row.assets();
                auditLogs = row.auditLogs();
                opsEvents = row.opsEvents();
            }
        } catch (RuntimeException ignored) {
            // Degraded: domain counts stay 0.
        }
        return new OpsDataCountsDto(
                students, admins, ops, students + admins + ops,
                questionSets, questions, papers, vocabWords, assets, auditLogs, opsEvents);
    }
}
