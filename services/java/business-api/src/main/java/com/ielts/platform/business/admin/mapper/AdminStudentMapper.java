package com.ielts.platform.business.admin.mapper;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for administrator student management (T14-2, ADR 0007 D7.1 / D7.5).
 *
 * <p>SQL lives in {@code classpath:mappers/admin/AdminStudentMapper.xml}. The list query, the
 * COUNT(*) query and the CSV export all go through this mapper so the filter can never drift
 * apart. Business branching (404 / idempotent 200 / 409) stays in
 * {@code AdminStudentService}: this interface only expresses row reads and conditional writes.
 *
 * <p>{@code role} is bound explicitly on every statement instead of being baked into the SQL, so
 * "student management only ever sees STUDENT accounts" is expressed once, at the call site.
 */
@Mapper
public interface AdminStudentMapper {

    /**
     * One page of matching student accounts. {@code sortKey} is one of the
     * {@code StudentSortKey} constants ({@code CREATED_AT}, {@code LAST_LOGIN_AT},
     * {@code DISPLAY_NAME}) and is resolved to a literal column by the XML {@code <choose>} block —
     * request text never reaches the ORDER BY clause. {@code limit} / {@code offset} come from
     * {@code app.admin.page.*} in the service layer.
     */
    List<AdminStudentRecord> selectStudents(
            @Param("role") String role,
            @Param("status") String status,
            @Param("pattern") String pattern,
            @Param("sortKey") String sortKey,
            @Param("descending") boolean descending,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    /** Total rows matching the same filter as {@link #selectStudents}. */
    long countStudents(
            @Param("role") String role,
            @Param("status") String status,
            @Param("pattern") String pattern
    );

    /**
     * One student account plus the number of live refresh-token families at {@code now}. Returns
     * {@code null} for unknown ids and for non-STUDENT accounts.
     */
    AdminStudentRecord selectStudentById(
            @Param("id") String id,
            @Param("role") String role,
            @Param("now") Instant now
    );

    /**
     * ADR 0004 conditional UPDATE with an explicit expected status: the stored status is part of
     * the WHERE clause and the affected row count is returned. Never rewritten as read-then-write.
     */
    int updateStatusIfExpected(
            @Param("id") String id,
            @Param("role") String role,
            @Param("targetStatus") String targetStatus,
            @Param("expectedStatus") String expectedStatus,
            @Param("updatedAt") Instant updatedAt
    );

    /**
     * ADR 0004 conditional UPDATE without an expected status: the row only matches while its
     * stored status differs from the target (no self-update).
     */
    int updateStatusIfDifferent(
            @Param("id") String id,
            @Param("role") String role,
            @Param("targetStatus") String targetStatus,
            @Param("updatedAt") Instant updatedAt
    );
}
