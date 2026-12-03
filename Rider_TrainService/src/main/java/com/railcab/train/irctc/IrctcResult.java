package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Outcome of one IRCTC call. Unlike a bare {@code null}, it says <em>why</em> a call produced no
 * data, which matters for cancellation and TDR: a timeout may mean IRCTC did act, while a rejection
 * means it did not.
 *
 * @param kind       how the call ended
 * @param httpStatus HTTP status, or 0 when none was received
 * @param body       parsed JSON body; {@code null} unless {@code kind} is {@link Kind#OK}
 * @param error      short description of a failure (never contains credentials)
 */
public record IrctcResult(Kind kind, int httpStatus, JsonNode body, String error) {

    /** How the call ended. */
    public enum Kind {
        /** 2xx response with a parsable JSON body. */
        OK,
        /** IRCTC answered with a non-2xx status. */
        HTTP_ERROR,
        /** No answer within the time limit; the outcome at IRCTC is unknown. */
        TIMEOUT,
        /** Connection or parse failure. */
        TRANSPORT_ERROR,
        /** The circuit breaker is open, so no call was made. */
        CIRCUIT_OPEN
    }

    public static IrctcResult ok(int status, JsonNode body) {
        return new IrctcResult(Kind.OK, status, body, null);
    }

    public static IrctcResult failure(Kind kind, int status, String error) {
        return new IrctcResult(kind, status, null, error);
    }

    public boolean isOk() {
        return kind == Kind.OK;
    }

    /** True when it is not known whether IRCTC processed the request. */
    public boolean isOutcomeUnknown() {
        return kind == Kind.TIMEOUT || kind == Kind.TRANSPORT_ERROR;
    }
}
