package com.ielts.platform.business.asset.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * Typed view of {@code app.storage.*}: storage root of uploaded assets, the public read URL
 * prefix and per-kind size limits. Values are bound from application.yml and fall back to
 * the defaults below when absent.
 */
@Component
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    private String root = "/data/uploads";
    private String publicBasePath = "/media";
    private long maxAudioBytes = 52_428_800L;
    private long maxImageBytes = 8_388_608L;
    private long maxPdfBytes = 52_428_800L;

    public String getRoot() {
        return root;
    }

    public void setRoot(String root) {
        this.root = root;
    }

    public String getPublicBasePath() {
        return publicBasePath;
    }

    public void setPublicBasePath(String publicBasePath) {
        this.publicBasePath = publicBasePath;
    }

    public long getMaxAudioBytes() {
        return maxAudioBytes;
    }

    public void setMaxAudioBytes(long maxAudioBytes) {
        this.maxAudioBytes = maxAudioBytes;
    }

    public long getMaxImageBytes() {
        return maxImageBytes;
    }

    public void setMaxImageBytes(long maxImageBytes) {
        this.maxImageBytes = maxImageBytes;
    }

    public long getMaxPdfBytes() {
        return maxPdfBytes;
    }

    public void setMaxPdfBytes(long maxPdfBytes) {
        this.maxPdfBytes = maxPdfBytes;
    }

    /** Normalised absolute storage root: every stored path must resolve inside it. */
    public Path rootPath() {
        return Path.of(root).toAbsolutePath().normalize();
    }

    /** Public URL base without a trailing slash (default {@code /media}). */
    public String normalizedPublicBasePath() {
        String base = publicBasePath == null ? "/media" : publicBasePath.strip();
        if (base.isEmpty()) {
            return "/media";
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }
}
