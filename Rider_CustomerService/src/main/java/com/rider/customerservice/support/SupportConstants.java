package com.rider.customerservice.support;

import com.rider.customerservice.shared.constants.ApiPathConstants;
import java.util.Set;

/** Fixed values of the customer support-ticket feature. */
public final class SupportConstants {

    private SupportConstants() {
    }

    /** Status every new ticket starts in. */
    public static final String STATUS_OPEN = "OPEN";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_RESOLVED = "RESOLVED";
    public static final String STATUS_CLOSED = "CLOSED";

    /** Statuses a ticket may be moved to. */
    public static final Set<String> VALID_STATUSES =
            Set.of(STATUS_OPEN, STATUS_IN_PROGRESS, STATUS_RESOLVED, STATUS_CLOSED);

    /** Base path of the support-ticket API. */
    public static final String SUPPORT_PATH = ApiPathConstants.CUSTOMER_API_BASE + "/support";
}
