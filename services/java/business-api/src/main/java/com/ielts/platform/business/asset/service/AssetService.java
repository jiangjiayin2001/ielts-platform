package com.ielts.platform.business.asset.service;

import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.asset.config.StorageProperties;
import com.ielts.platform.business.asset.domain.AssetException;
import com.ielts.platform.business.asset.domain.AssetKind;
import com.ielts.platform.business.asset.domain.AssetRow;
import com.ielts.platform.business.asset.domain.MediaFile;
import com.ielts.platform.business.asset.dto.AssetDeletedDto;
import com.ielts.platform.business.asset.dto.AssetItemDto;
import com.ielts.platform.business.asset.dto.AssetListDataDto;
import com.ielts.platform.business.asset.repository.AssetRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Asset upload, listing, deletion and public read support (T55).
 *
 * <p>Security and integrity rules: only ADMIN callers may upload/list/delete (enforced by the
 * HTTP rules, {@code @PreAuthorize} and {@link CurrentUser#requireAdmin()}); validation runs in
 * the order size → MIME allow-list → magic bytes so a forged extension cannot bypass the type
 * check; files are stored under {@code {root}/yyyy/MM/{uuid}.{ext}} with a SHA-256 checksum;
 * every resolved path is normalised and must stay inside the configured storage root. Audit
 * notes never include the full storage path.
 */
@Service
public class AssetService {

    public static final String ACTION_ASSET_UPLOAD = "ASSET_UPLOADED";
    public static final String ACTION_ASSET_DELETE = "ASSET_DELETED";

    private static final Logger LOGGER = LoggerFactory.getLogger(AssetService.class);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_ORIGINAL_NAME_LENGTH = 255;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final int HEADER_BYTES = 16;
    private static final int COPY_BUFFER_BYTES = 8192;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter STORAGE_DATE_FOLDERS =
            DateTimeFormatter.ofPattern("yyyy/MM").withZone(ZoneOffset.UTC);

    private static final Map<AssetKind, Set<String>> ALLOWED_MIME_TYPES = Map.of(
            AssetKind.AUDIO,
            Set.of("audio/mpeg", "audio/wav", "audio/x-wav", "audio/mp4", "audio/x-m4a", "audio/m4a"),
            AssetKind.IMAGE,
            Set.of("image/jpeg", "image/png", "image/webp"),
            AssetKind.PDF,
            Set.of("application/pdf"));

    private final AssetRepository repository;
    private final AuditLogRepository auditLogRepository;
    private final StorageProperties properties;

    public AssetService(
            AssetRepository repository,
            AuditLogRepository auditLogRepository,
            StorageProperties properties
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
        this.properties = properties;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AssetListDataDto listAssets(
            String rawKind,
            String rawKeyword,
            Integer rawPage,
            Integer rawPageSize
    ) {
        requireAdmin();
        AssetKind kind = optionalKind(rawKind);
        String keyword = normalizeKeyword(rawKeyword);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        int page = normalizePage(rawPage);
        int pageSize = normalizePageSize(rawPageSize);
        String kindName = kind == null ? null : kind.name();

        long totalElements = repository.count(kindName, pattern);
        long offset = (long) page * pageSize;
        List<AssetRow> rows = totalElements == 0 || offset >= totalElements
                ? List.of()
                : repository.findPage(kindName, pattern, pageSize, offset);
        List<AssetItemDto> items = new ArrayList<>(rows.size());
        for (AssetRow row : rows) {
            items.add(toItemDto(row));
        }
        return new AssetListDataDto(
                items,
                new PageMetaDto(page, pageSize, totalElements, totalPages(totalElements, pageSize)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AssetItemDto uploadAsset(MultipartFile file, String rawKind, String clientIp) {
        UUID actorUserId = requireAdmin();
        if (file == null || file.isEmpty()) {
            throw AuthException.validation("file", "Must not be empty.");
        }
        String originalName = sanitizeOriginalName(file.getOriginalFilename());
        String mimeType = normalizeMimeType(file.getContentType());
        AssetKind kind = resolveKind(rawKind, mimeType);
        long sizeBytes = file.getSize();
        if (sizeBytes > maxBytesFor(kind)) {
            throw AssetException.tooLarge();
        }
        if (!ALLOWED_MIME_TYPES.get(kind).contains(mimeType)) {
            throw AssetException.typeNotAllowed();
        }
        byte[] header = readHeader(file);
        if (!matchesMagic(mimeType, header)) {
            throw AssetException.typeNotAllowed();
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        String assetId = UUID.randomUUID().toString();
        String extension = extensionFor(mimeType);
        String storagePath = STORAGE_DATE_FOLDERS.format(now) + "/" + assetId + "." + extension;
        Path target = resolveUnderRoot(storagePath);
        if (target == null) {
            throw new IllegalStateException("Invalid storage path");
        }
        String checksum;
        try {
            checksum = storeFile(file, target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store asset", ex);
        }

        AssetRow row = new AssetRow(
                assetId,
                kind.name(),
                mimeType,
                sizeBytes,
                checksum,
                originalName,
                storagePath,
                actorUserId.toString(),
                now);
        try {
            repository.save(row);
        } catch (RuntimeException ex) {
            deleteQuietly(target, assetId);
            throw ex;
        }
        recordAudit(ACTION_ASSET_UPLOAD, actorUserId, clientIp,
                "kind=" + kind.name() + ";bytes=" + sizeBytes);
        return toItemDto(row);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AssetDeletedDto deleteAsset(String rawAssetId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID assetId = requireUuid(rawAssetId);
        AssetRow row = repository.findById(assetId.toString()).orElseThrow(AssetException::notFound);
        int deleted = repository.deleteById(assetId.toString());
        if (deleted == 0) {
            throw AssetException.notFound();
        }
        deletePhysicalFile(row.storagePath(), assetId);
        recordAudit(ACTION_ASSET_DELETE, actorUserId, clientIp,
                "assetId=" + assetId + ";kind=" + row.kind());
        return new AssetDeletedDto(assetId.toString());
    }

    /**
     * Resolves a public {@code /media/...} relative path to a stored file. Path traversal
     * attempts (including {@code ..} segments, absolute paths, backslashes and drive letters)
     * are rejected with 404 before any database or filesystem access happens.
     */
    @Transactional(readOnly = true)
    public MediaFile openMedia(String rawStoragePath) {
        String relative = normalizeRelativePath(rawStoragePath);
        if (relative == null) {
            throw AssetException.notFound();
        }
        AssetRow row = repository.findByStoragePath(relative).orElseThrow(AssetException::notFound);
        Path target = resolveUnderRoot(row.storagePath());
        if (target == null || !Files.isRegularFile(target)) {
            throw AssetException.notFound();
        }
        return new MediaFile(target, row.mimeType(), row.sizeBytes());
    }

    // --- helpers ---

    private AssetItemDto toItemDto(AssetRow row) {
        String url = properties.normalizedPublicBasePath() + "/" + row.storagePath();
        return new AssetItemDto(
                row.id(),
                row.kind(),
                url,
                row.originalName(),
                row.sizeBytes(),
                row.mimeType(),
                row.checksumSha256(),
                UTC_SECONDS.format(row.createdAt()));
    }

    private AssetKind resolveKind(String rawKind, String mimeType) {
        String value = trimToNull(rawKind);
        if (value == null) {
            if (mimeType.startsWith("audio/")) {
                return AssetKind.AUDIO;
            }
            if (mimeType.startsWith("image/")) {
                return AssetKind.IMAGE;
            }
            if ("application/pdf".equals(mimeType)) {
                return AssetKind.PDF;
            }
            throw AssetException.typeNotAllowed();
        }
        try {
            return AssetKind.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("kind", "Must be one of AUDIO, IMAGE, PDF.");
        }
    }

    private static AssetKind optionalKind(String rawKind) {
        String value = trimToNull(rawKind);
        if (value == null) {
            return null;
        }
        try {
            return AssetKind.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("kind", "Must be one of AUDIO, IMAGE, PDF.");
        }
    }

    private long maxBytesFor(AssetKind kind) {
        return switch (kind) {
            case AUDIO -> properties.getMaxAudioBytes();
            case IMAGE -> properties.getMaxImageBytes();
            case PDF -> properties.getMaxPdfBytes();
        };
    }

    private static String extensionFor(String mimeType) {
        return switch (mimeType) {
            case "audio/mpeg" -> "mp3";
            case "audio/wav", "audio/x-wav" -> "wav";
            case "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a";
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            case "application/pdf" -> "pdf";
            default -> throw AssetException.typeNotAllowed();
        };
    }

    private static String normalizeMimeType(String raw) {
        if (raw == null) {
            throw AssetException.typeNotAllowed();
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        int semicolon = value.indexOf(';');
        if (semicolon >= 0) {
            value = value.substring(0, semicolon).strip();
        }
        if (value.isEmpty()) {
            throw AssetException.typeNotAllowed();
        }
        return value;
    }

    private static byte[] readHeader(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(HEADER_BYTES);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read upload", ex);
        }
    }

    private static boolean matchesMagic(String mimeType, byte[] header) {
        return switch (mimeType) {
            case "image/jpeg" -> startsWith(header, 0, 0xFF, 0xD8, 0xFF);
            case "image/png" -> startsWith(header, 0, 0x89, 0x50, 0x4E, 0x47);
            case "image/webp" -> startsWith(header, 0, 'R', 'I', 'F', 'F')
                    && startsWith(header, 8, 'W', 'E', 'B', 'P');
            case "audio/mpeg" -> startsWith(header, 0, 'I', 'D', '3')
                    || (header.length >= 2
                    && (header[0] & 0xFF) == 0xFF
                    && ((header[1] & 0xFF) == 0xFB
                    || (header[1] & 0xFF) == 0xF3
                    || (header[1] & 0xFF) == 0xF2));
            case "audio/wav", "audio/x-wav" -> startsWith(header, 0, 'R', 'I', 'F', 'F')
                    && startsWith(header, 8, 'W', 'A', 'V', 'E');
            case "audio/mp4", "audio/x-m4a", "audio/m4a" -> startsWith(header, 4, 'f', 't', 'y', 'p');
            case "application/pdf" -> startsWith(header, 0, '%', 'P', 'D', 'F');
            default -> false;
        };
    }

    private static boolean startsWith(byte[] data, int offset, int... expected) {
        if (data == null || offset < 0 || data.length < offset + expected.length) {
            return false;
        }
        for (int index = 0; index < expected.length; index++) {
            if ((data[offset + index] & 0xFF) != expected[index]) {
                return false;
            }
        }
        return true;
    }

    private static String storeFile(MultipartFile file, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
        try (InputStream in = file.getInputStream();
             OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[COPY_BUFFER_BYTES];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private Path resolveUnderRoot(String storagePath) {
        String relative = normalizeRelativePath(storagePath);
        if (relative == null) {
            return null;
        }
        try {
            Path root = properties.rootPath();
            Path candidate = root.resolve(relative).normalize();
            if (!candidate.startsWith(root) || candidate.equals(root)) {
                return null;
            }
            return candidate;
        } catch (InvalidPathException ex) {
            return null;
        }
    }

    private static String normalizeRelativePath(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.strip();
        if (value.isEmpty()
                || value.startsWith("/")
                || value.startsWith("\\")
                || value.contains("..")
                || value.contains("\\")
                || value.contains(":")
                || value.indexOf('\0') >= 0) {
            return null;
        }
        return value;
    }

    private void deletePhysicalFile(String storagePath, UUID assetId) {
        Path target = resolveUnderRoot(storagePath);
        if (target == null) {
            return;
        }
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            // 文件删除失败不影响记录删除，残留文件不包含敏感信息；日志只记 id 与异常类名。
            LOGGER.warn("asset_file_delete_failed assetId={} error={}",
                    assetId, ex.getClass().getSimpleName());
        }
    }

    private static void deleteQuietly(Path target, String assetId) {
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            LOGGER.warn("asset_file_cleanup_failed assetId={} error={}",
                    assetId, ex.getClass().getSimpleName());
        }
    }

    private void recordAudit(String action, UUID actorUserId, String clientIp, String note) {
        String traceId = MDC.get("trace_id");
        auditLogRepository.record(new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                UserRole.ADMIN.name(),
                action,
                null,
                AuditEntry.RESULT_SUCCESS,
                clientIp,
                traceId == null || traceId.length() > MAX_TRACE_ID_LENGTH ? null : traceId,
                note,
                Instant.now()));
    }

    private static UUID requireAdmin() {
        UUID actorUserId = CurrentUser.requireUserId();
        CurrentUser.requireAdmin();
        return actorUserId;
    }

    private static UUID requireUuid(String raw) {
        if (raw == null || raw.length() > MAX_ID_LENGTH) {
            throw AuthException.validation("assetId", "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("assetId", "Must be a valid UUID.");
        }
    }

    private static int normalizePage(Integer rawPage) {
        if (rawPage == null) {
            return 0;
        }
        if (rawPage < 0) {
            throw AuthException.validation("page", "Must be at least 0.");
        }
        return rawPage;
    }

    private static int normalizePageSize(Integer rawPageSize) {
        if (rawPageSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawPageSize < 1) {
            throw AuthException.validation("pageSize", "Must be at least 1.");
        }
        return Math.min(rawPageSize, MAX_PAGE_SIZE);
    }

    private static int totalPages(long totalElements, int pageSize) {
        return totalElements == 0 ? 0 : (int) ((totalElements + pageSize - 1) / pageSize);
    }

    private static String normalizeKeyword(String raw) {
        String keyword = trimToNull(raw);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static String sanitizeOriginalName(String raw) {
        if (raw == null) {
            return "file";
        }
        String normalized = raw.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        name = name.strip();
        if (name.isEmpty()) {
            return "file";
        }
        return name.length() > MAX_ORIGINAL_NAME_LENGTH
                ? name.substring(0, MAX_ORIGINAL_NAME_LENGTH)
                : name;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
