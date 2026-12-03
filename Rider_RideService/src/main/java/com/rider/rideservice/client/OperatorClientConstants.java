package com.rider.rideservice.client;

/** Paths and values of the operating-model (UAM) and sale-operator (Rider_FranchiseService) internal lookups. */
public final class OperatorClientConstants {

    /** UAM: the model of an organization today. Path variable: tenant id. */
    public static final String OPERATING_MODEL_PATH = "/api/v1/uam/internal/organizations/{tenantId}/operating-model";

    /** Rider_FranchiseService: the franchise covering a place for an application. */
    public static final String OPERATOR_PATH = "/api/v1/franchise/internal/operator";
    public static final String PARAM_TENANT_ID = "tenantId";
    public static final String PARAM_APPLICATION_CODE = "applicationCode";
    public static final String PARAM_LOCATION_ID = "locationId";
    /** The pickup point, so the franchise service can find the most specific place (a ward inside the city). */
    public static final String PARAM_LAT = "lat";
    public static final String PARAM_LNG = "lng";

    /** Rider_FranchiseService: how a sale is split by the commission plan in force (body {@code {requestObject: {...}}}). */
    public static final String SALE_SPLIT_PATH = "/api/v1/franchise/internal/sales/splits";
    public static final String REQUEST_OBJECT_FIELD = "requestObject";

    /** Rider_FranchiseService: books a sale to the commission ledger, once per event id (plain JSON body). */
    public static final String LEDGER_POSTING_PATH = "/api/v1/franchise/internal/ledger/postings";
    /** Fields and values of the posting answer: {@code responseObject.wallet} says what became of the Wallet booking. */
    public static final String RESPONSE_OBJECT_FIELD = "responseObject";
    public static final String WALLET_FIELD = "wallet";
    public static final String SALE_REVERSED = "SALE_REVERSED";
    /** The only answer that means a sale sent with a payment was booked as a Wallet journal (the payer was charged). */
    public static final String SALE_BOOKED = "SALE_BOOKED";
    /** The franchise service has its sales journal switched off: a sale sent with a payment was not booked. */
    public static final String SALES_JOURNAL_DISABLED = "SALES_JOURNAL_DISABLED";
    /** Error code of a sale the wallet refused for good. */
    public static final String SALE_REFUSED_CODE = "SALE_REFUSED";
    /** How a ride was paid, in the posting's payment. */
    public static final String PAYMENT_WALLET = "WALLET";
    public static final String PAYMENT_GATEWAY = "GATEWAY";
    public static final String PAYMENT_CASH = "CASH";

    /** Names of the two downstreams in the resilience metrics and errors. */
    public static final String UAM_DOWNSTREAM = "uam-service";
    public static final String FRANCHISE_DOWNSTREAM = "franchise-service";
    /** Config, named when a FRANCHISE or HYBRID booking's pickup city could not be resolved. */
    public static final String CONFIG_DOWNSTREAM = "config-service";

    /** UAM's model value for an organization that runs through franchises (any value not listed here is DIRECT). */
    public static final String MODEL_FRANCHISE = "FRANCHISE";
    /** UAM's model value for an organization run by franchises where they cover the place and by itself elsewhere. */
    public static final String MODEL_HYBRID = "HYBRID";

    private OperatorClientConstants() {
    }
}
