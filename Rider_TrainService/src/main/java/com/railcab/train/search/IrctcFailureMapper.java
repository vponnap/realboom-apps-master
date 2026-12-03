package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.IrctcResult;
import org.springframework.http.HttpStatus;

/**
 * Turns a failed {@link IrctcResult} into the {@link TrainException} the caller should see, so an IRCTC
 * outage is reported as such instead of looking like "no data".
 */
public final class IrctcFailureMapper {

    private IrctcFailureMapper() {
    }

    /**
     * @param result a result that is not usable (non-OK, or OK without a body)
     * @param action short phrase completing "while ...", e.g. "searching trains"
     * @return 504 for a timeout, 503 when the circuit is open, 502 for everything else
     */
    public static TrainException toException(IrctcResult result, String action) {
        IrctcResult.Kind kind = result == null ? IrctcResult.Kind.TRANSPORT_ERROR : result.kind();
        return switch (kind) {
            case TIMEOUT -> new TrainException(
                    "IRCTC did not respond in time while " + action + ". Please try again.", HttpStatus.GATEWAY_TIMEOUT);
            case CIRCUIT_OPEN -> new TrainException(
                    "IRCTC is temporarily unavailable. Please try again shortly.", HttpStatus.SERVICE_UNAVAILABLE);
            case HTTP_ERROR, TRANSPORT_ERROR, OK -> new TrainException(
                    "IRCTC could not complete the request while " + action + ".", HttpStatus.BAD_GATEWAY);
        };
    }
}
