package com.matrimonial.api.dto.engagement;

import com.matrimonial.api.service.engagement.EngagementPolicy;

/**
 * What the signed-in customer may do themselves; the apps hide what is false. The server enforces every one of these, so this
 * is only a hint for the screens.
 */
public record EngagementPolicyResponse(
        EngagementPolicy.Mode mode,
        String operatingModel,
        boolean directInterestAllowed,
        boolean chatAllowed,
        boolean contactDisclosureAllowed,
        boolean personalDetailsEditable) {

    public static EngagementPolicyResponse of(EngagementPolicy policy) {
        return new EngagementPolicyResponse(policy.mode(), policy.operatingModel(), policy.directInterestAllowed(), policy.chatAllowed(),
                policy.contactDisclosureAllowed(), !policy.agentLed());
    }
}
