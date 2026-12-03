package com.railcab.franchise.domain.commission;

/** Who a share of a payment goes to. TAX is booked by the system for the GST part and is never a plan line. */
public enum CommissionParty {
    PLATFORM,
    OWNER,
    AGENT,
    REFERRER,
    CUSTOMER_POOL,
    MEMBER_CASHBACK,
    /**
     * Who delivered the sale (the driver of a ride, the restaurant of an order, the seller): with PLATFORM it lets a plan say
     * "the platform takes x, the rest goes to the provider" (the provider as remainder party), for company-run and franchise
     * sales alike (docs/OPERATING_MODEL_DESIGN.md, section 6). Its share is paid by the service that settles the sale.
     */
    PROVIDER,
    TAX
}
