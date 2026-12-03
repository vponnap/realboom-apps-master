package com.matrimonial.api.util;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.Comparator;
import java.util.List;

/**
 * Slices an already-fully-fetched list into a Spring Data Page - for lists naturally bounded
 * by a single user's own activity (their sent interests, favorites, matches, ...) where a real
 * DB-pushed Pageable query isn't worth the extra repository plumbing. Not for anything
 * unbounded across all users (that needs a real paginated query instead).
 *
 * Always takes an explicit Comparator rather than trying to honor Pageable.getSort() - this
 * type has no way to generically apply a client-supplied sort property to an
 * already-in-memory list of arbitrary response DTOs, so every caller states its own
 * (fixed, not client-configurable) ordering up front instead of silently ignoring one.
 */
public final class InMemoryPaginator {

    private InMemoryPaginator() {
    }

    public static <T> Page<T> paginate(List<T> all, Pageable pageable, Comparator<T> order) {
        List<T> sorted = all.stream().sorted(order).toList();
        int fromIndex = Math.min((int) pageable.getOffset(), sorted.size());
        int toIndex = Math.min(fromIndex + pageable.getPageSize(), sorted.size());
        return new PageImpl<>(sorted.subList(fromIndex, toIndex), pageable, sorted.size());
    }
}
