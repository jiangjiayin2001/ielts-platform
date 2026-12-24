package com.ielts.platform.business.admin.domain;

/**
 * Email masking for administrator responses (D14 / D17).
 *
 * <p>Only the first character of the local part is kept, followed by three asterisks and the
 * domain, e.g. {@code learner@example.com} becomes {@code l***@example.com}. Raw addresses are
 * never returned to admins and never written to audit entries.
 */
public final class MaskedEmail {

    private static final String MASK = "***";
    private static final String AT = "@";

    private MaskedEmail() {
    }

    /**
     * Returns the masked form of a stored email address. A malformed value degrades to the
     * bare mask so the raw value can never leak through this method.
     */
    public static String mask(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 0 || at == email.length() - 1) {
            return MASK;
        }
        String localPart = email.substring(0, at);
        String domain = email.substring(at + 1);
        return localPart.charAt(0) + MASK + AT + domain;
    }
}
