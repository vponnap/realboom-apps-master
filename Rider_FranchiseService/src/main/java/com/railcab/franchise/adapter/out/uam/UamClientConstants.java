package com.railcab.franchise.adapter.out.uam;

/** Wire values of the calls to Rider_UAM's internal franchise-access API. */
final class UamClientConstants {

    /** Header carrying the shared service-to-service credential. */
    static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";

    /** Base path of UAM's franchise-access API. */
    static final String BASE_PATH = "/api/v1/uam/internal/franchise-access";
    /** UAM's internal lookup of an organization's operating model today. */
    static final String OPERATING_MODEL_PATH = "/api/v1/uam/internal/organizations/{tenant}/operating-model";

    /** Most accounts UAM looks up in one call (its own cap). */
    static final int USER_BATCH_SIZE = 100;

    private UamClientConstants() {
    }
}
