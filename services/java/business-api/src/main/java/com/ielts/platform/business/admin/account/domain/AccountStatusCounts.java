package com.ielts.platform.business.admin.account.domain;

/** Per-status account counts under the same role/keyword scope (OPS excluded in SQL). */
public record AccountStatusCounts(
        int pending,
        int active,
        int disabled,
        int locked
) {
    public static AccountStatusCounts empty() {
        return new AccountStatusCounts(0, 0, 0, 0);
    }
}
