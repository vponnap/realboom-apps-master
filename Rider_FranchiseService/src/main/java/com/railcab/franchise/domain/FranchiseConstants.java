package com.railcab.franchise.domain;

import java.util.Set;

/** Fixed values of franchises: one owner runs one franchise for one or more applications, each with its own fee and agent limit. */
public final class FranchiseConstants {

    /** Currency an amount is recorded in when nothing else names one (franchise.currency overrides it in a deployment). */
    public static final String DEFAULT_CURRENCY = "INR";

    public static final String CODE_SEPARATOR = "-";

    /** How often a create is retried when another create took the same generated number first. */
    public static final int MAX_CODE_ATTEMPTS = 3;

    public static final int MAX_AGENT_LIMIT = 100_000;

    /** Most applications one franchise can take. */
    public static final int MAX_APPLICATIONS = 20;

    /** Longest city, country name or state name of a plan (the column's length). */
    public static final int MAX_PLAN_TEXT_LENGTH = 100;

    /** Longest district code of a plan (the column's length). */
    public static final int MAX_DISTRICT_CODE_LENGTH = 20;

    /** Longest state code of a plan. */
    public static final int MAX_STATE_CODE_LENGTH = 10;

    /** Most agents listed for one franchise in a single answer. */
    public static final int MAX_AGENTS_LISTED = 500;

    /** Status of a franchise that can be used. */
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_SUSPENDED = "SUSPENDED";
    public static final String STATUS_CLOSED = "CLOSED";

    /** How long the organization's operating model read from UAM is kept for the franchise screens' DIRECT notice. */
    public static final long OPERATING_MODEL_CACHE_SECONDS = 60;

    /** Most organizations whose operating model is kept at once; the cache is emptied when it is full. */
    public static final int OPERATING_MODEL_CACHE_MAX_ENTRIES = 1000;


    /** What a person placed in a franchise is. */
    public static final String MEMBER_TYPE_AGENT = "AGENT";

    /**
     * A driver who rides for a franchise (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D1). Shared contract name: other services and
     * streams use exactly this value. A driver never uses an agent place, never counts against the agent limit and is not franchise
     * staff (not in the franchiseIds token claim).
     */
    public static final String MEMBER_TYPE_DRIVER = "DRIVER";

    /** The application a driver membership is recorded for: a franchise takes drivers only when it has this application. */
    public static final String DRIVER_APPLICATION_CODE = "BESTRIDE_RIDER_APP";

    /** Place types that count as a driver's "city" when the franchises a driver can join are listed by city. */
    public static final Set<String> DRIVER_CITY_PLACE_TYPES = Set.of("CITY", "MUNICIPALITY", "TOWN");

    /** How many levels up a franchise's place the city is looked for (places are at most a few levels deep; stops a damaged loop). */
    public static final int MAX_PLACE_DEPTH = 20;

    /** Most franchises listed as driver options for one organization in a single answer. */
    public static final int MAX_DRIVER_FRANCHISE_OPTIONS = 500;

    /** Longest driver name, email and phone kept on a membership (the columns' lengths). */
    public static final int MAX_MEMBER_NAME_LENGTH = 200;
    public static final int MAX_MEMBER_EMAIL_LENGTH = 200;
    public static final int MAX_MEMBER_PHONE_LENGTH = 50;

    /** Status of a member that uses one of the franchise's places. */
    public static final String MEMBER_ACTIVE = "ACTIVE";

    /** Status of a member whose place is reserved while the login is being made; counts against the limit only until it expires. */
    public static final String MEMBER_PENDING = "PENDING";

    /** Prefix of the placeholder login id a reservation carries until the real login exists. */
    public static final String PENDING_USER_PREFIX = "pending-";

    /** Status of a member that no longer uses a place. */
    public static final String MEMBER_REMOVED = "REMOVED";

    /** Counter of failed clean-ups after a failed agent onboarding (a reservation or a login left behind). */
    public static final String CLEANUP_FAILURE_METRIC = "franchise_onboarding_cleanup_failures_total";

    /** Role codes ending like this mean administering an organization in UAM, so a franchise role must never end like this. */
    public static final String ADMIN_ROLE_SUFFIX = "_ADMIN";

    /** Privileges of the franchise owner role: their franchises, agents and members, and their own earnings and payouts. */
    public static final Set<String> OWNER_ROLE_PRIVILEGES = FranchiseRolePrivileges.OWNER;

    /** Privileges of the franchise agent role: only the agent's own earnings and payouts. */
    public static final Set<String> AGENT_ROLE_PRIVILEGES = FranchiseRolePrivileges.AGENT;

    /** Counter of failed attempts to repair the franchise roles (UAM down or refusing); the next start tries again. */
    public static final String ROLE_REPAIR_FAILURE_METRIC = "franchise_role_repair_failures_total";

    /** Counter of failed attempts to make the owner and agent roles of a newly created application (UAM down or refusing); the next run tries again. */
    public static final String ROLE_RECONCILE_FAILURE_METRIC = "franchise_role_reconcile_failures_total";

    /** Separator between the base role code and the application code in an application-scoped role, e.g. {@code FRANCHISE_OWNER_MATRIMONY}. */
    public static final String ROLE_CODE_SEPARATOR = "_";

    /** Calling code given to a ten-digit phone number typed without one (the platform's home market, India); a number with its own code keeps it. */
    public static final String DEFAULT_PHONE_CALLING_CODE = "91";
    /** Name of an application-scoped role: the label, then the application's name. */
    public static final String ROLE_NAME_TEMPLATE = "%s - %s";
    public static final String OWNER_ROLE_NAME = "Franchise owner";
    public static final String OWNER_ROLE_DESCRIPTION = "Runs a franchise: sees it and adds its agents.";
    public static final String OWNER_ROLE_DESCRIPTION_FOR_APPLICATION = "Runs a franchise in %s: sees it and adds its agents.";
    public static final String AGENT_ROLE_NAME = "Franchise agent";
    public static final String AGENT_ROLE_DESCRIPTION = "Works for a franchise in the application it was given access to.";
    public static final String AGENT_ROLE_DESCRIPTION_FOR_APPLICATION = "Works for a franchise in %s.";

    /**
     * Applications sold by place (a ride or a delivery happens somewhere): a franchise for one of them must cover a place, or the
     * resolver can never route a sale to it. The fallback of the event catalog (docs/FRANCHISE_PLAN.md build contract) until the
     * catalog's {@code location_based} flag backs {@link ApplicationPlaceRule}.
     */
    public static final Set<String> LOCATION_BASED_APPLICATIONS = Set.of("BESTRIDE_RIDER_APP", "FOOD_DELIVER_APP");

    /** Refusal of a location-based application without a place: %s is the application code. */
    public static final String PLACE_REQUIRED_MESSAGE = "%s is sold by place, so the franchise must cover one: choose a city, town or "
            + "municipality (or a ward, mandal or village inside one, or a district or state for a wider area)";

    /** Most franchise applications without a place the set-up checklist lists at once (the rest show up as these are fixed). */
    public static final int MAX_PLACELESS_LISTED = 200;

    private FranchiseConstants() {
    }
}
