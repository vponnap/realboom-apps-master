package com.railcab.franchise.domain.named;

import java.util.Optional;

/** Port to the named plans the applications of franchises follow; every call is limited to one organization. */
public interface PlanLinkStore {

    /** Links an application of a franchise to the named plans in {@code links} (the kinds left blank are not linked). */
    void link(String tenantId, String franchiseId, String applicationCode, PlanLinks links, String actorUserId);

    /** The code of the named plan of {@code kind} the application follows, if any. */
    Optional<String> find(String tenantId, String franchiseId, String applicationCode, NamedPlanKind kind);

    /** Every named plan the application follows. */
    PlanLinks find(String tenantId, String franchiseId, String applicationCode);
}
