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

    /** Updates {@code users.status} and {@code updated_at}; returns the number of affected rows. */
    int updateStatus(UUID studentId, StudentStatus status, Instant now);
}
