package com.ielts.platform.business.asset.service;

import com.ielts.platform.business.asset.config.StorageProperties;
import com.ielts.platform.business.asset.domain.AssetErrorCodes;
import com.ielts.platform.business.asset.domain.AssetException;
import com.ielts.platform.business.asset.domain.AssetRow;
import com.ielts.platform.business.asset.dto.AssetItemDto;
import com.ielts.platform.business.asset.repository.AssetRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** T55 asset upload rules (Mockito, no database). */
class AssetServiceTest {

    private static final UUID ACTOR_ID =
            UUID.fromString("11111111-1111-4111-8111-111111111112");
    private static final String CLIENT_IP = "127.0.0.1";

    @TempDir
    Path storageRoot;

    private AssetRepository repository;
    private AuditLogRepository auditLogRepository;
    private StorageProperties properties;
    private AssetService service;

    @BeforeEach
    void setUp() {
        repository = mock(AssetRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        properties = new StorageProperties();
        properties.setRoot(storageRoot.toString());
        service = new AssetService(repository, auditLogRepository, properties);
        authenticateAdmin();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("upload WAV passes magic check, stores yyyy/MM/uuid.wav and returns a /media/ url")
    void uploadsWavFile() throws IOException {
        byte[] wav = wavBytes();
        MockMultipartFile file = new MockMultipartFile(
                "file", "C20T1P1.wav", "audio/wav", wav);

        AssetItemDto result = service.uploadAsset(file, "AUDIO", CLIENT_IP);

        assertThat(result.kind()).isEqualTo("AUDIO");
        assertThat(result.mimeType()).isEqualTo("audio/wav");
        assertThat(result.originalName()).isEqualTo("C20T1P1.wav");
        assertThat(result.sizeBytes()).isEqualTo(wav.length);
        assertThat(result.checksumSha256()).hasSize(64);
        assertThat(result.createdAt()).endsWith("Z");
        assertThat(result.url()).startsWith("/media/");
        assertThat(result.url()).matches("/media/\\d{4}/\\d{2}/[0-9a-f-]{36}\\.wav");

        String relativePath = result.url().substring("/media/".length());
        Path stored = storageRoot.resolve(relativePath);
        assertThat(Files.isRegularFile(stored)).isTrue();
        assertThat(Files.readAllBytes(stored)).isEqualTo(wav);
        verify(repository).save(any(AssetRow.class));
        verify(auditLogRepository).record(argThat((AuditEntry entry) ->
                entry != null
                        && AssetService.ACTION_ASSET_UPLOAD.equals(entry.action())
                        && entry.note() != null
                        && entry.note().contains("kind=AUDIO")
                        && entry.note().contains("bytes=" + wav.length)
                        && !entry.note().contains("/media/")));
    }

    @Test
    @DisplayName("a .mp3 file whose bytes start with %PDF is rejected with 400 ASSET_TYPE_NOT_ALLOWED")
    void rejectsForgedExtension() {
        MockMultipartFile forged = new MockMultipartFile(
                "file",
                "fake.mp3",
                "audio/mpeg",
                "%PDF-1.4 forged content".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.uploadAsset(forged, "AUDIO", CLIENT_IP))
                .isInstanceOfSatisfying(AssetException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.code()).isEqualTo(AssetErrorCodes.ASSET_TYPE_NOT_ALLOWED);
                });
        verify(repository, never()).save(any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("a file above max-audio-bytes is rejected with 413 ASSET_TOO_LARGE")
    void rejectsOversizedAudio() {
        properties.setMaxAudioBytes(4);
        MockMultipartFile oversized = new MockMultipartFile(
                "file", "big.wav", "audio/wav", wavBytes());

        assertThatThrownBy(() -> service.uploadAsset(oversized, "AUDIO", CLIENT_IP))
                .isInstanceOfSatisfying(AssetException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
                    assertThat(ex.code()).isEqualTo(AssetErrorCodes.ASSET_TOO_LARGE);
                });
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("deleting an unknown asset id is rejected with 404 ASSET_NOT_FOUND")
    void rejectsDeleteOfMissingAsset() {
        String missingId = UUID.randomUUID().toString();
        when(repository.findById(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteAsset(missingId, CLIENT_IP))
                .isInstanceOfSatisfying(AssetException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.code()).isEqualTo(AssetErrorCodes.ASSET_NOT_FOUND);
                });
        verify(repository, never()).deleteById(anyString());
    }

    @Test
    @DisplayName("a /media path traversal request returns 404 without touching the repository or disk")
    void rejectsMediaPathTraversal() {
        assertThatThrownBy(() -> service.openMedia("../../secrets/mysql_root_password"))
                .isInstanceOfSatisfying(AssetException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.code()).isEqualTo(AssetErrorCodes.ASSET_NOT_FOUND);
                });
        verifyNoInteractions(repository);
        assertThat(storageRoot.resolve("../../secrets/mysql_root_password")).isNotNull();
        // 未创建任何越界文件，也从未读取过它。
        assertThat(Files.exists(storageRoot.getParent().resolve("secrets/mysql_root_password")))
                .isFalse();
    }

    private static byte[] wavBytes() {
        byte[] wav = new byte[64];
        wav[0] = 'R';
        wav[1] = 'I';
        wav[2] = 'F';
        wav[3] = 'F';
        wav[8] = 'W';
        wav[9] = 'A';
        wav[10] = 'V';
        wav[11] = 'E';
        return wav;
    }

    private static void authenticateAdmin() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ACTOR_ID.toString())
                .claim("role", "ADMIN")
                .issuedAt(Instant.parse("2026-12-25T00:00:00Z"))
                .expiresAt(Instant.parse("2026-12-25T02:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.ADMIN)))));
    }
}
