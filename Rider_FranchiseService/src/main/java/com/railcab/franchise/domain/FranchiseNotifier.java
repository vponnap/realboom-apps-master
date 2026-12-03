package com.railcab.franchise.domain;

import com.railcab.franchise.domain.FranchiseModels.FranchiseWelcome;
import com.railcab.franchise.domain.FranchiseModels.MoreAgentsRequest;

/** Port to the messages franchises send. Sending is best-effort: a message that cannot be sent must never undo an onboarding. */
public interface FranchiseNotifier {

    /** Tells the person they now belong to the franchise, which applications they were given, and how to sign in. */
    void welcome(FranchiseWelcome welcome);

    /** Tells the organization's administrator that an owner wants more agent places; false when there is nobody to tell. */
    boolean moreAgentsRequested(MoreAgentsRequest request);
}
