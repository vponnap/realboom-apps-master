package com.railcab.config.qa.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for the endpoint inventory; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaEndpointRepository {

    /** Every row (documented or not), at most {@code limit}, by module, sub-module, path and method. */
    List<QaEndpoint> findAll(int limit);

    /** Inserts or replaces (by id) all of them. */
    void saveAll(Collection<QaEndpoint> endpoints);

    /** Removes the rows with these ids. */
    void deleteAllById(Collection<String> ids);

    Optional<QaEndpoint> findById(String id);

    /** A page by module, sub-module, path, method and the number of matches. Size is already capped by the caller. */
    QaEndpointSlice search(QaEndpointFilter filter, int page, int size);
}
