package com.rider.onboardingservice.integration.nms;

/** Fixed wire values of the Rider_NMS client. */
public final class NmsConstants {

    /** Base path of the NMS API, appended to an explicit host-only address. */
    public static final String NMS_API_PATH = "/api/v1/nms";
    /** Send endpoint, relative to {@link #NMS_API_PATH}. */
    public static final String NOTIFY_PATH = "/notify";

    private NmsConstants() {
    }
}
