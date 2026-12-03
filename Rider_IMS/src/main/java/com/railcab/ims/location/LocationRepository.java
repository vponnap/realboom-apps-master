package com.railcab.ims.location;

import java.util.List;
import java.util.Optional;

/**
 * Store-agnostic port. Implemented by {@code LocationMongoRepositoryAdapter} or
 * {@code LocationJpaRepositoryAdapter} depending on {@code railcab.ims.persistence.type}.
 */
public interface LocationRepository {
    Location save(Location location);

    Optional<Location> findById(String id);

    boolean existsBySiteIdAndCodeIgnoreCase(String siteId, String code);

    boolean existsRootByCodeIgnoreCase(String code);

    List<Location> findBySiteId(String siteId);

    List<Location> findByParentId(String parentId);

    List<Location> findSiteRoots();
}
