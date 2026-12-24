package com.ielts.platform.business.admin.repository;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.domain.StudentQuery;
import com.ielts.platform.business.admin.domain.StudentSort;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.admin.mapper.AdminStudentMapper;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * MyBatis implementation of {@link AdminStudentRepository} (T14-2 / ADR 0007).
 *
 * <p>This class is deliberately thin: it maps domain input onto mapper parameters and MyBatis rows
 * back onto {@link AdminStudentRecord}. All SQL lives in {@code mappers/admin/AdminStudentMapper.xml},
 * every statement is bound to {@link UserRole#STUDENT}, and the conditional status update keeps
 * returning the affected row count so the service can apply the ADR 0004 / D19 branches.
 */
@Repository
public class MyBatisAdminStudentRepository implements AdminStudentRepository {

    private static final String ROLE_STUDENT = UserRole.STUDENT.name();

    private final AdminStudentMapper mapper;

    public MyBatisAdminStudentRepository(AdminStudentMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<AdminStudentRecord> findStudents(StudentQuery query, StudentSort sort, int limit, long offset) {
        return mapper.selectStudents(
                ROLE_STUDENT,
                toDatabaseStatus(query.status()),
                toPattern(query),
                sort.key().name(),
                sort.descending(),
                limit,
                offset
        );
    }

    @Override
    public long countStudents(StudentQuery query) {
        return mapper.countStudents(ROLE_STUDENT, toDatabaseStatus(query.status()), toPattern(query));
    }

    @Override
    public Optional<AdminStudentRecord> findStudentById(UUID studentId, Instant now) {
        return Optional.ofNullable(mapper.selectStudentById(studentId.toString(), ROLE_STUDENT, now));
    }

    @Override
    public int updateStatus(UUID studentId, StudentStatus status, StudentStatus expectedStatus, Instant now) {
        String id = studentId.toString();
        String targetStatus = status.toDatabase();
        if (expectedStatus != null) {
            return mapper.updateStatusIfExpected(id, ROLE_STUDENT, targetStatus, expectedStatus.toDatabase(), now);
        }
        return mapper.updateStatusIfDifferent(id, ROLE_STUDENT, targetStatus, now);
    }

    private static String toDatabaseStatus(StudentStatus status) {
        return status == null ? null : status.toDatabase();
    }

    /**
     * {@code null} when the keyword is absent, so the XML {@code <if>} drops the whole LIKE block
     * instead of matching on {@code %%}.
     */
    private static String toPattern(StudentQuery query) {
        return query.query() == null ? null : LikePattern.containsPattern(query.query());
    }
}
