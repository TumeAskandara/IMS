package com.ims.tenant;

import java.util.function.Supplier;

/**
 * Holds the id of the company (tenant) the current thread is working for.
 *
 * <p>It is set by {@code JwtAuthenticationFilter} for authenticated requests and by
 * {@code AuthService} while a user logs in, and is always cleared when the request ends.
 * Hibernate reads it (through {@link TenantIdentifierResolver}) every time it opens a session,
 * so it must be set <em>before</em> the transaction that needs it begins.</p>
 */
public final class TenantContext {

    /** Value Hibernate sees when no company is active. No company ever has this id. */
    public static final Long NO_TENANT = 0L;

    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long companyId) {
        CURRENT.set(companyId);
    }

    /** @return the active company id, or {@code null} when none is active. */
    public static Long get() {
        return CURRENT.get();
    }

    /** @return the active company id, or {@link #NO_TENANT} when none is active. */
    public static Long getOrNone() {
        Long id = CURRENT.get();
        return id != null ? id : NO_TENANT;
    }

    /** @return the active company id; fails when none is active. */
    public static Long require() {
        Long id = CURRENT.get();
        if (id == null) {
            throw new IllegalStateException("No company (tenant) is active in the current context");
        }
        return id;
    }

    public static void clear() {
        CURRENT.remove();
    }

    /** Runs {@code action} as another company, then restores whatever was active before. */
    public static <T> T callAs(Long companyId, Supplier<T> action) {
        Long previous = CURRENT.get();
        CURRENT.set(companyId);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static void runAs(Long companyId, Runnable action) {
        callAs(companyId, () -> {
            action.run();
            return null;
        });
    }
}
