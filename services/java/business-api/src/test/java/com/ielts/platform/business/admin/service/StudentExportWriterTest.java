package com.ielts.platform.business.admin.service;

import com.ielts.platform.business.admin.dto.StudentSummaryDto;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StudentExportWriterTest {

    private final StudentExportWriter writer = new StudentExportWriter();

    @Test
    void writesUtf8BomHeaderAndCrlfLineEndings() {
        byte[] bytes = writer.write(List.of());

        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);
        String text = new String(bytes, StandardCharsets.UTF_8).substring(1);
        assertThat(text).isEqualTo("id,emailMasked,displayName,status,role,createdAt,lastLoginAt\r\n");
    }

    @Test
    void guardsAgainstCsvFormulaInjectionForEveryTriggerCharacter() {
        byte[] bytes = writer.write(List.of(
                row("id-1", "l***@example.com", "=SUM(A1)", "2026-12-24T08:00:00Z"),
                row("id-2", "l***@example.com", "+1-555", "2026-12-24T08:00:00Z"),
                row("id-3", "l***@example.com", "-cmd", "2026-12-24T08:00:00Z"),
                row("id-4", "l***@example.com", "@evil", "2026-12-24T08:00:00Z")
        ));

        String csv = new String(bytes, StandardCharsets.UTF_8).substring(1);
        assertThat(csv).contains("'=SUM(A1)");
        assertThat(csv).contains("'+1-555");
        assertThat(csv).contains("'-cmd");
        assertThat(csv).contains("'@evil");
        assertThat(csv).doesNotContain(",=SUM(A1)");
    }

    @Test
    void quotesFieldsContainingCommaQuoteOrNewline() {
        byte[] bytes = writer.write(List.of(
                row("id-1", "l***@example.com", "Doe, John", "2026-12-24T08:00:00Z"),
                row("id-2", "l***@example.com", "Quote \"Q\"", "2026-12-24T08:00:00Z"),
                row("id-3", "l***@example.com", "Line\nBreak", "2026-12-24T08:00:00Z"),
                row("id-4", "l***@example.com", "=cmd,\"x\"", "2026-12-24T08:00:00Z")
        ));

        String csv = new String(bytes, StandardCharsets.UTF_8).substring(1);
        assertThat(csv).contains("\"Doe, John\"");
        assertThat(csv).contains("\"Quote \"\"Q\"\"\"");
        assertThat(csv).contains("\"Line\nBreak\"");
        assertThat(csv).contains("\"'=cmd,\"\"x\"\"\"");
    }

    @Test
    void rendersNullLastLoginAsEmptyColumn() {
        StudentSummaryDto withoutLogin = new StudentSummaryDto(
                "id-1", "l***@example.com", "Learner", "ACTIVE", "STUDENT", "2026-12-24T08:00:00Z", null);
        StudentSummaryDto withLogin = new StudentSummaryDto(
                "id-2", "a***@example.com", "Alice", "SUSPENDED", "STUDENT",
                "2026-12-24T08:00:00Z", "2026-12-24T09:30:00Z");

        String csv = new String(writer.write(List.of(withoutLogin, withLogin)), StandardCharsets.UTF_8).substring(1);

        assertThat(csv).isEqualTo(
                "id,emailMasked,displayName,status,role,createdAt,lastLoginAt\r\n"
                        + "id-1,l***@example.com,Learner,ACTIVE,STUDENT,2026-12-24T08:00:00Z,\r\n"
                        + "id-2,a***@example.com,Alice,SUSPENDED,STUDENT,2026-12-24T08:00:00Z,2026-12-24T09:30:00Z\r\n");
    }

    private static StudentSummaryDto row(String id, String emailMasked, String displayName, String createdAt) {
        return new StudentSummaryDto(id, emailMasked, displayName, "ACTIVE", "STUDENT", createdAt, null);
    }
}
