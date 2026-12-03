package com.matrimonial.api.service.engagement;

/**
 * What a customer may do on their own, decided by the organization's operating model (docs/OPERATING_MODEL_DESIGN.md).
 * <ul>
 *   <li>{@link Mode#SELF_SERVICE}: company-run behaviour. The customer sends interests, chats and unlocks contact details.</li>
 *   <li>{@link Mode#AGENT_LED}: franchise-run behaviour. The customer browses and asks their agent; the agents of the two sides
 *       mediate, set up the meeting and take both parties' answers. No interest, chat or phone/email is exposed to the customer.</li>
 * </ul>
 *
 * @param mode           who drives the engagement
 * @param operatingModel the organization's model that led to it (DIRECT, FRANCHISE, HYBRID), or null when unknown / not checked
 */
public record EngagementPolicy(Mode mode, String operatingModel) {

    /** Who drives the engagement between two customers. */
    public enum Mode {
        SELF_SERVICE,
        AGENT_LED
    }

    public static EngagementPolicy selfService(String operatingModel) {
        return new EngagementPolicy(Mode.SELF_SERVICE, operatingModel);
    }

    public static EngagementPolicy agentLed(String operatingModel) {
        return new EngagementPolicy(Mode.AGENT_LED, operatingModel);
    }

    public boolean agentLed() {
        return mode == Mode.AGENT_LED;
    }

    /** True when the customer may send an interest to another customer directly. */
    public boolean directInterestAllowed() {
        return !agentLed();
    }

    /** True when the customer may message another customer directly. */
    public boolean chatAllowed() {
        return !agentLed();
    }

    /** True when the customer may be shown another customer's phone and email. */
    public boolean contactDisclosureAllowed() {
        return !agentLed();
    }

    /** The more restrictive of two policies: agent-led if either is. */
    public EngagementPolicy strictest(EngagementPolicy other) {
        return agentLed() ? this : other.agentLed() ? other : this;
    }
}
