package com.railcab.wallet.application.view;

/**
 * An app an agent can add credits in.
 *
 * @param appCode     app code
 * @param displayName name shown to the agent
 * @param granted     whether the agent's own access includes the app (a load needs it)
 */
public record AgentAppView(String appCode, String displayName, boolean granted) {
}
