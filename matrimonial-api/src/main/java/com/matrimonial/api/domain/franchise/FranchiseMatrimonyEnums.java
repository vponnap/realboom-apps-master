package com.matrimonial.api.domain.franchise;

/** The closed sets used by the franchise (broker-led) matrimony flow. */
public final class FranchiseMatrimonyEnums {

    private FranchiseMatrimonyEnums() {
    }

    /** Who gave the answer the agent is recording. */
    public enum AnsweredBy { CUSTOMER, PARENT, FAMILY }

    /** How the answer reached the agent. */
    public enum AnswerChannel { IN_PERSON, PHONE, OTHER }

    /** How the customer's consent to be listed and shown was captured. */
    public enum ConsentMode { SIGNED_FORM, OTP, VERBAL_RECORDED }

    /** Which side of a proposal: A is shown first, B is shown to them. */
    public enum Side { A, B }

    /** Where the success-fee posting to the franchise commission ledger stands once a marriage is confirmed. */
    public enum CommissionStatus {
        /** Confirmed, not yet booked (the franchise service was down or has no plan yet); retried in the background. */
        PENDING,
        /** Booked to the ledger. */
        POSTED,
        /** No success fee is configured, so there is nothing to book. */
        NOT_REQUIRED
    }

    /** The kind of work a customer does, for the biodata card. */
    public enum JobSector { GOVERNMENT, PRIVATE, BUSINESS, AGRICULTURE, SELF_EMPLOYED, OTHER }
}
