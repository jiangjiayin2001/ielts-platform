package com.ielts.platform.business.ops.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Typed view of {@code app.ops.monitor.*}: switches and bounds of the operations request audit.
 * Values are bound from application.yml and fall back to the defaults below when absent.
 */
@Component
@ConfigurationProperties(prefix = "app.ops.monitor")
public class OpsMonitorProperties {

    private boolean enabled = true;
    private int slowThresholdMs = 800;
    private boolean includeSuccessfulReads = true;
    private int retentionDays = 7;
    private int queueCapacity = 1000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getSlowThresholdMs() {
        return slowThresholdMs;
    }

    public void setSlowThresholdMs(int slowThresholdMs) {
        this.slowThresholdMs = slowThresholdMs;
    }

    public boolean isIncludeSuccessfulReads() {
        return includeSuccessfulReads;
    }

    public void setIncludeSuccessfulReads(boolean includeSuccessfulReads) {
        this.includeSuccessfulReads = includeSuccessfulReads;
    }

    public int getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(int retentionDays) {
        this.retentionDays = retentionDays;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }
}
