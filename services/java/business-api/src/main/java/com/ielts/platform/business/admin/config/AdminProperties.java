package com.ielts.platform.business.admin.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Typed view of {@code app.admin.*}: admin pagination and export limits are configuration, never
 * hard-coded (D17). Values are bound from application.yml and validated on startup.
 */
@Component
@Validated
@ConfigurationProperties(prefix = "app.admin")
public class AdminProperties {

    @Valid
    private PageSize pageSize = new PageSize();

    @Valid
    private Export export = new Export();

    public PageSize getPageSize() {
        return pageSize;
    }

    public void setPageSize(PageSize pageSize) {
        this.pageSize = pageSize;
    }

    public Export getExport() {
        return export;
    }

    public void setExport(Export export) {
        this.export = export;
    }

    /** {@code app.admin.page-size.*}: default page size and the hard upper cap (values above clamp). */
    public static class PageSize {

        @Min(1)
        @Max(100)
        private int defaultSize = 20;

        @Min(1)
        @Max(100)
        private int max = 100;

        /** Binds {@code app.admin.page-size.default} (cannot be named {@code default} in Java). */
        public int getDefault() {
            return defaultSize;
        }

        public void setDefault(int value) {
            this.defaultSize = value;
        }

        public int getMax() {
            return max;
        }

        public void setMax(int max) {
            this.max = max;
        }

        @AssertTrue(message = "app.admin.page-size.default must not exceed app.admin.page-size.max")
        public boolean isDefaultWithinMax() {
            return defaultSize <= max;
        }
    }

    /** {@code app.admin.export.*}: the export row bound; exceeding it fails instead of truncating. */
    public static class Export {

        @Min(1)
        @Max(100000)
        private int maxRows = 5000;

        public int getMaxRows() {
            return maxRows;
        }

        public void setMaxRows(int maxRows) {
            this.maxRows = maxRows;
        }
    }
}
