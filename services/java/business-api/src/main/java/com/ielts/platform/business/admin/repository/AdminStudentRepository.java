package com.ielts.platform.business.admin.repository;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.StudentQuery;
import com.ielts.platform.business.admin.domain.StudentSort;
import com.ielts.platform.business.admin.domain.StudentStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence boundary for administrator student management. Implementations must apply the
 * exact same filter ({@link StudentQuery}) to both the page query and the total count.
 */
public interface AdminStudentRepository {

    /** Returns one page of matching student accounts ordered by the whitelisted sort. */
    List<AdminStudentRecord> findStudents(StudentQuery query, StudentSort sort, int limit, long offset);

    /** Returns the total number of accounts matching the same {@link StudentQuery} filters. */
    long countStudents(StudentQuery query);

    /**
     * Returns one student account with the number of live refresh-token families at {@code now}.
     * Only accounts whose role is STUDENT are visible to student management.
     */
    Optional<AdminStudentRecord> findStudentById(UUID studentId, Instant now);

    /**
     * Conditionally updates {@code users.status} and {@code updated_at} in a single statement
     * (D19 / ADR 0004: no read-then-write) and returns the number of affected rows.
     *
     * <p>When {@code expectedStatus} is non-null the row only matches while its stored status
     * still equals {@code expectedStatus}; when it is null the row only matches while its
     * stored status differs from {@code targetStatus} (no self-update). A return value of
     * {@code 0} therefore means: unknown / non-STUDENT row, already in the target status, or a
     * stale {@code expectedStatus} — the caller disambiguates inside the same transaction.
     */
    int updateStatus(UUID studentId, StudentStatus targetStatus, StudentStatus expectedStatus, Instant now);
}
