package com.railcab.ims.security.rbac;

import java.util.Optional;

public interface BreakGlassElevationRepository {
    BreakGlassElevation save(BreakGlassElevation elevation);

    Optional<BreakGlassElevation> findById(String id);
}
