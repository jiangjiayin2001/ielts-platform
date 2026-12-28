package com.ielts.platform.business.admin.api;

import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.domain.MaskedEmail;
import com.ielts.platform.business.admin.domain.StudentQuery;
import com.ielts.platform.business.admin.domain.StudentSort;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.admin.repository.AdminStudentRepository;
import com.ielts.platform.business.identity.security.UserRole;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory {@link AdminStudentRepository} mirroring the JDBC semantics: STUDENT-only visibility,
 * shared filters, whitelisted sort and status updates.
 */
final class InMemoryAdminStudentRepository implements AdminStudentRepository {

    private final ConcurrentHashMap<UUID, AdminStudentRecord> byId = new ConcurrentHashMap<>();

    void seed(AdminStudentRecord record) {
        byId.put(record.id(), record);
    }

    AdminStudentRecord require(UUID id) {
        AdminStudentRecord record = byId.get(id);
        if (record == null) {
            throw new AssertionError("Expected student not found: " + id);
        }
        return record;
    }

    void clear() {
        byId.clear();
    }

    @Override
    public List<AdminStudentRecord> findStudents(StudentQuery query, StudentSort sort, int limit, long offset) {
        return byId.values().stream()
                .filter(record -> matches(record, query))
                .sorted(comparator(sort))
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public long countStudents(StudentQuery query) {
        return byId.values().stream().filter(record -> matches(record, query)).count();
    }

    @Override
    public Optional<AdminStudentRecord> findStudentById(UUID studentId, Instant now) {
        return Optional.ofNullable(byId.get(studentId))
                .filter(record -> record.role() == UserRole.STUDENT);
    }

    @Override
    public int updateStatus(UUID studentId, StudentStatus status, StudentStatus expectedStatus, Instant now) {
        AdminStudentRecord current = byId.get(studentId);
        if (current == null || current.role() != UserRole.STUDENT) {
            return 0;
        }
        if (expectedStatus != null) {
            // Mirrors "WHERE ... AND status = ?": a stale expectedStatus matches no row.
            if (current.status() != expectedStatus) {
                return 0;
            }
        } else if (current.status() == status) {
            // Mirrors "WHERE ... AND status <> ?": no self-update, no affected row.
            return 0;
        }
        byId.put(studentId, new AdminStudentRecord(
                current.id(), current.email(), current.displayName(), status, current.role(),
                current.timezone(), current.locale(), current.createdAt(), current.lastLoginAt(),
                current.activeSessionCount()));
        return 1;
    }

    private static boolean matches(AdminStudentRecord record, StudentQuery query) {
        if (record.role() != UserRole.STUDENT) {
            return false;
        }
        if (query.status() != null && record.status() != query.status()) {
            return false;
        }
        if (query.query() != null) {
            String needle = query.query();
            return LikePattern.containsIgnoreCase(record.email(), needle)
                    || LikePattern.containsIgnoreCase(record.displayName(), needle)
                    || LikePattern.containsIgnoreCase(MaskedEmail.mask(record.email()), needle);
        }
        return true;
    }

    private static Comparator<AdminStudentRecord> comparator(StudentSort sort) {
        Comparator<AdminStudentRecord> base = switch (sort.key()) {
            case CREATED_AT -> Comparator.comparing(
                    AdminStudentRecord::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case LAST_LOGIN_AT -> Comparator.comparing(
                    AdminStudentRecord::lastLoginAt, Comparator.nullsFirst(Comparator.naturalOrder()));
            case DISPLAY_NAME -> Comparator.comparing(
                    AdminStudentRecord::displayName, String.CASE_INSENSITIVE_ORDER);
        };
        Comparator<AdminStudentRecord> directed = sort.descending() ? base.reversed() : base;
        return directed.thenComparing(AdminStudentRecord::id, Comparator.naturalOrder());
    }
}
