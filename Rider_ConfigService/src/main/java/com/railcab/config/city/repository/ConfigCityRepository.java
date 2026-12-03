package com.railcab.config.city.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.config.security.TenantAccess;

/**
 * Persistence port for {@link ConfigCity}. A city belongs to one organization ({@code tenantId}) or, when that is
 * null, is shared by every organization. A duplicate code within the same owner raises a data-integrity violation.
 */
public interface ConfigCityRepository {

    ConfigCity save(ConfigCity city);

    /** The city with this code owned by exactly this organization ({@code tenantId} null = the shared city). */
    Optional<ConfigCity> findExact(String code, String tenantId);

    /** The city an organization uses for a code: its own, otherwise the shared one (never another organization's). */
    default Optional<ConfigCity> findByCodeFor(String code, String tenantId) {
        if (tenantId != null) {
            Optional<ConfigCity> own = findExact(code, tenantId);
            if (own.isPresent()) {
                return own;
            }
        }
        return findExact(code, null);
    }

    /** The city for the current caller's organization. */
    default Optional<ConfigCity> findByCode(String code) {
        return findByCodeFor(code, TenantAccess.stamp());
    }

    /**
     * Cities the current caller may read (its organization's plus the shared ones, so a code can appear twice when
     * both exist), ordered by code; {@code activeOnly} limits to active ones.
     */
    List<ConfigCity> findAll(boolean activeOnly);

    /**
     * Every city owned by exactly this organization ({@code tenantId} null = the shared cities), regardless of the
     * caller; used to check that LIVE service areas of one owner do not overlap.
     */
    List<ConfigCity> findAllOwnedBy(String tenantId);

    /**
     * Active cities visible to an organization: its own plus the shared ones (shared only when {@code tenantId} is
     * null), regardless of the caller, ordered by code.
     */
    List<ConfigCity> findActiveVisibleTo(String tenantId);
}
