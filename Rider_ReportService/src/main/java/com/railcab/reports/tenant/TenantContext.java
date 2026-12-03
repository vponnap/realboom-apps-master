package com.railcab.reports.tenant;

import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import org.springframework.util.StringUtils;

/**
 * The organization (tenant) the current thread works for.
 *
 * <p>For a request the gateway sets it from the verified token ({@code X-Tenant-Id}); {@code GatewayAuthFilter} binds it
 * here and clears it afterwards. Background work (queue workers, schedulers, async tasks) carries the tenant of the data
 * it handles and binds it with {@link #callAs(String, Supplier)} / {@link #runAs(String, Runnable)}; executors propagate
 * it through {@link TenantContextTaskDecorator}.
 *
 * <p>Persistence adapters read the tenant from here: every query on organization-owned data filters on it and every write
 * stamps it. There is deliberately no "all organizations" scope: maintenance jobs that sweep every organization list the
 * organizations through {@code TenantDirectory} and process each one with {@link #runAs(String, Runnable)}.
 */
public final class TenantContext {

    private static final ThreadLocal<Scope> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    /** The bound organization id, or empty when none is bound . */
    public static Optional<String> currentTenantId() {
        Scope scope = HOLDER.get();
        return scope == null ? Optional.empty() : Optional.ofNullable(scope.tenantId());
    }

    /**
     * The bound organization id.
     *
     * @throws TenantRequiredException when no organization is bound; callers must not fall back to a default
     */
    public static String requireTenantId() {
        return currentTenantId().orElseThrow(TenantRequiredException::new);
    }

    /** Binds {@code tenantId} to the current thread; pair with {@link #clear()} in a {@code finally}. */
    public static void set(String tenantId) {
        if (!StringUtils.hasText(tenantId)) {
            HOLDER.remove();
            return;
        }
        HOLDER.set(new Scope(tenantId.trim()));
    }

    /** Removes whatever is bound to the current thread. */
    public static void clear() {
        HOLDER.remove();
    }

    /** Runs {@code action} for {@code tenantId}, restoring the previous binding afterwards. */
    public static <T> T callAs(String tenantId, Supplier<T> action) {
        if (!StringUtils.hasText(tenantId)) {
            throw new TenantRequiredException();
        }
        return within(new Scope(tenantId.trim()), action);
    }

    /** Runs {@code action} for {@code tenantId}, restoring the previous binding afterwards. */
    public static void runAs(String tenantId, Runnable action) {
        callAs(tenantId, () -> {
            action.run();
            return null;
        });
    }

    /** Wraps a task so it runs with the organization bound at the time of wrapping. */
    public static Runnable wrap(Runnable task) {
        Scope captured = HOLDER.get();
        return () -> within(captured, () -> {
            task.run();
            return null;
        });
    }

    /** Wraps a callable so it runs with the organization bound at the time of wrapping. */
    public static <V> Callable<V> wrap(Callable<V> task) {
        Scope captured = HOLDER.get();
        return () -> {
            Scope previous = HOLDER.get();
            bind(captured);
            try {
                return task.call();
            } finally {
                bind(previous);
            }
        };
    }

    private static <T> T within(Scope scope, Supplier<T> action) {
        Scope previous = HOLDER.get();
        bind(scope);
        try {
            return action.get();
        } finally {
            bind(previous);
        }
    }

    private static void bind(Scope scope) {
        if (scope == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(scope);
        }
    }

    private record Scope(String tenantId) {
    }
}
