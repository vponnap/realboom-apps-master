package com.matrimonial.api.repository;

import com.matrimonial.api.domain.PhotoHash;

import java.util.List;
import java.util.Optional;

/** Port for the perceptual hashes of profile photos. */
public interface PhotoHashRepository {
    PhotoHash save(PhotoHash hash);

    Optional<PhotoHash> findById(String id);

    /** Hashes of the organization that agree on at least one band with the given ones (a bounded candidate set, to be compared exactly). */
    List<PhotoHash> findCandidates(String tenantId, int band0, int band1, int band2, int band3);
}
