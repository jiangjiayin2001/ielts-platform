package com.ielts.platform.business.admin.service;

import com.ielts.platform.business.admin.dto.StudentSummaryDto;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Builds the admin student CSV export.
 *
 * <p>Format guarantees: UTF-8 with a leading BOM (Excel-friendly), CRLF row terminators, a fixed
 * header, RFC 4180 quoting for values containing comma/quote/newline, and formula-injection
 * neutralisation (a leading {@code = + - @} is prefixed with a single quote).
 */
@Component
public class StudentExportWriter {

    static final String HEADER = "id,emailMasked,displayName,status,role,createdAt,lastLoginAt";
    private static final String CRLF = "\r\n";
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final String FORMULA_TRIGGERS = "=+-@";

    public byte[] write(List<StudentSummaryDto> rows) {
        StringBuilder csv = new StringBuilder(HEADER).append(CRLF);
        for (StudentSummaryDto row : rows) {
            csv.append(field(row.id())).append(',')
                    .append(field(row.emailMasked())).append(',')
                    .append(field(row.displayName())).append(',')
                    .append(field(row.status())).append(',')
                    .append(field(row.role())).append(',')
                    .append(field(row.createdAt())).append(',')
                    .append(field(row.lastLoginAt())).append(CRLF);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(UTF8_BOM.length + csv.length());
        out.writeBytes(UTF8_BOM);
        out.writeBytes(csv.toString().getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private static String field(String value) {
        if (value == null) {
            return "";
        }
        String guarded = !value.isEmpty() && FORMULA_TRIGGERS.indexOf(value.charAt(0)) >= 0
                ? "'" + value
                : value;
        if (guarded.indexOf(',') >= 0 || guarded.indexOf('"') >= 0
                || guarded.indexOf('\r') >= 0 || guarded.indexOf('\n') >= 0) {
            return "\"" + guarded.replace("\"", "\"\"") + "\"";
        }
        return guarded;
    }
}
