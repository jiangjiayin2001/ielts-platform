package com.ielts.platform.business.admin.domain;

import com.ielts.platform.business.identity.domain.UserAccount;

/**
 * Frozen account lifecycle state for administrator student management (D17).
 *
 * <p>SUSPENDED is never a third state next to a soft delete: accounts are either usable
 * ({@link #ACTIVE}) or suspended ({@link #SUSPENDED}). The enum mirrors the database CHECK
 * constraint {@code ck_users_status} introduced by V11, which is the single source of truth.
 */
public enum StudentStatus {
    ACTIVE,
    SUSPENDED;

    /**
     * Maps the persisted {@code users.status} value to the frozen contract vocabulary.
     * The legacy V10 value {@code DISABLED} was rewritten to {@code SUSPENDED} by V11 and is
     * accepted here defensively so a not-yet-migrated row never turns into a 500.
     */
    public static StudentStatus fromDatabase(String value) {
        if (ACTIVE.name().equals(value)) {
            return ACTIVE;
        }
        if (SUSPENDED.name().equals(value) || UserAccount.STATUS_DISABLED.equals(value)) {
            return SUSPENDED;
        }
        throw new IllegalStateException("Unsupported student status value: " + value);
    }

    /** Value persisted in {@code users.status}; always one of the V11 CHECK literals. */
    public String toDatabase() {
        return name();
    }
}
