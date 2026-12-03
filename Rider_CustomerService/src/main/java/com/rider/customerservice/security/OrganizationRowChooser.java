package com.rider.customerservice.security;

import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Picks the one row a caller should see when the same natural key (a phone number, a GSTIN) may exist in several
 * organizations. A caller with an organization gets its own organization's row first, else the unowned (legacy or
 * shared) row, and never another organization's; a user without an organization sees only unowned rows; an
 * unrestricted backend caller gets the unowned row first, else the oldest. Never throws on several matches.
 */
@Slf4j
public final class OrganizationRowChooser {

    private OrganizationRowChooser() {
    }

    /**
     * @param rowsOldestFirst every row sharing the key, ordered oldest first (the order breaks ties)
     * @param tenantOf        reads a row's organization id
     * @param scope           the caller's scope
     */
    public static <T> Optional<T> choose(List<T> rowsOldestFirst, Function<T, String> tenantOf, TenantAccess.Scope scope) {
        List<T> visible = rowsOldestFirst.stream().filter(row -> scope.allows(tenantOf.apply(row))).toList();
        if (visible.isEmpty()) {
            return Optional.empty();
        }
        if (visible.size() > 1 && scope.unrestricted()) {
            log.debug("{} rows share the same key for an unrestricted caller; choosing the unowned one, else the oldest.", visible.size());
        }
        if (scope.hasTenant()) {
            Optional<T> own = visible.stream().filter(row -> scope.tenantId().equals(tenantOf.apply(row))).findFirst();
            if (own.isPresent()) {
                return own;
            }
        }
        Optional<T> unowned = visible.stream().filter(row -> tenantOf.apply(row) == null || tenantOf.apply(row).isBlank()).findFirst();
        return unowned.isPresent() ? unowned : Optional.of(visible.get(0));
    }
}
