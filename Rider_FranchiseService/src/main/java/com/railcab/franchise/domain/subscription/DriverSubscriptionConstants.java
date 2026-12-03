package com.railcab.franchise.domain.subscription;

import java.math.BigDecimal;
import java.time.ZoneId;

/** Fixed values of driver subscriptions (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D5-D8 and D11). */
public final class DriverSubscriptionConstants {

    /** The commission event the subscription money is shared by (OWNER + PLATFORM lines of its plan). */
    public static final String EVENT_TYPE = "DRIVER_SUBSCRIPTION";

    /** The application (vertical, and the Wallet app) driver subscriptions belong to. */
    public static final String VERTICAL = "BESTRIDE_RIDER_APP";

    /** Periods, cashback days and reminders follow the calendar of this zone. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    /** Event id of a period's charge: prefix + subscription id + ":" + period start (yyyy-MM-dd). */
    public static final String CHARGE_EVENT_PREFIX = "driver-subscription:";

    /** Event id of a charge's cashback: prefix + the same subscription id and period start. */
    public static final String CASHBACK_EVENT_PREFIX = "driver-subscription-cashback:";

    /** Separator between the parts of an event id. */
    public static final String EVENT_SEPARATOR = ":";

    /** Wallet reference of the platform-funded cashback (journal PROMOTION_CREDIT). */
    public static final String CASHBACK_REFERENCE = "DRIVER_SUBSCRIPTION_CASHBACK";

    /** Cashback of a plan that names none. */
    public static final BigDecimal DEFAULT_CASHBACK_PERCENT = new BigDecimal("50");

    /** Plan id the ledger entry of a subscription carries when no commission plan applies and the platform takes it all. */
    public static final String PLATFORM_FALLBACK_PLAN_ID = "driver-subscription-platform";

    /** Version stored with {@link #PLATFORM_FALLBACK_PLAN_ID}. */
    public static final int PLATFORM_FALLBACK_PLAN_VERSION = 0;

    /** Money is kept to this many decimals. */
    public static final int MONEY_SCALE = 2;

    /** An ISO 4217 currency code. */
    public static final String CURRENCY_PATTERN = "[A-Z]{3}";

    /** Longest plan name. */
    public static final int MAX_PLAN_NAME_LENGTH = 100;

    /** Most plans an organization lists at once (plans are few: one per period per scope). */
    public static final int MAX_PLANS_LISTED = 200;

    private DriverSubscriptionConstants() {
    }
}
