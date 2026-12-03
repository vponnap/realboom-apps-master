package com.railcab.train.booking.dto;

import java.util.Map;

/**
 * A lifecycle payload plus the exact success message the API attaches to it (several cancellation / TDR
 * endpoints choose between messages). Shared with the cancellation features.
 *
 * @param data    response payload
 * @param message success message
 */
public record TrainLifecycleResult(Map<String, Object> data, String message) {
}
