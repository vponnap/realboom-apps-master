package com.railcab.train.cancellation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.railcab.train.cancellation.CancellationJson.nullSafe;
import static com.railcab.train.cancellation.CancellationJson.text;

/**
 * Pure transformation of a booking's stored IRCTC response after a successful cancellation: marks the
 * cancelled passengers, appends to {@code cancellation_history} and works out the new booking status.
 */
public final class CancellationBookingUpdater {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private CancellationBookingUpdater() {
    }

    /**
     * Result of applying a cancellation.
     *
     * @param updatedResponse   the new booking response JSON
     * @param passengerStatuses current status of every passenger after the cancellation
     * @param newStatus         new booking IRCTC status
     * @param cancelledCount    passengers now cancelled
     */
    public record Applied(ObjectNode updatedResponse, List<String> passengerStatuses, String newStatus, long cancelledCount) {
    }

    /**
     * Applies a successful IRCTC cancellation to the stored booking response. Idempotent per
     * {@code agentCanTxnId}: a second call does not add a second history entry.
     *
     * @param br0            the stored response (may be empty)
     * @param psgnToken      the Y/N token that was cancelled
     * @param irctcResp      the IRCTC cancel response (or a synthetic one built from refund details)
     * @param pnrPassengers  fresh passenger list from a PNR enquiry, or null
     * @param agentCanTxnId  the agent cancellation id
     * @param reservationId  the IRCTC reservation id
     * @param now            time of the cancellation
     * @param currentStatus  the booking's current IRCTC status (kept when no passenger changed)
     * @return the update
     */
    public static Applied apply(JsonNode br0, String psgnToken, JsonNode irctcResp, JsonNode pnrPassengers,
                                String agentCanTxnId, String reservationId, Instant now, String currentStatus) {
        JsonNode refundAmount = irctcResp.get("refundAmount");
        JsonNode charges = irctcResp.get("cancellationCharges");
        List<String> reported = new ArrayList<>();
        JsonNode reportedNode = irctcResp.get("currentStatus");
        if (reportedNode != null && reportedNode.isArray()) {
            reportedNode.forEach(n -> reported.add(n.isNull() ? null : n.asText()));
        }

        ObjectNode updated = br0.isObject() ? ((ObjectNode) br0).deepCopy() : NODES.objectNode();
        String key = CancellationJson.passengerKey(updated);
        if (key != null && updated.get(key).isArray()) {
            ArrayNode passengers = (ArrayNode) updated.get(key);
            ArrayNode next = NODES.arrayNode();
            for (int i = 0; i < passengers.size(); i++) {
                ObjectNode p = passengers.get(i).isObject() ? ((ObjectNode) passengers.get(i)).deepCopy() : NODES.objectNode();
                String status = i < reported.size() && reported.get(i) != null ? reported.get(i)
                        : (i < psgnToken.length() && psgnToken.charAt(i) == 'Y' ? "CAN" : text(p, "currentStatus"));
                if (status != null) {
                    p.put("currentStatus", status);
                } else {
                    p.putNull("currentStatus");
                }
                if ("CAN".equals(status)) {
                    p.put("bookingStatus", "CAN");
                    p.put("bookingStatusDetails", "CANCELLED");
                    p.put("currentStatusDetails", "CANCELLED");
                    p.put("currentBerthNo", "0");
                    p.put("currentCoachId", "");
                }
                next.add(p);
            }
            updated.set(key, next);
        }

        ArrayNode history = updated.has("cancellation_history") && updated.get("cancellation_history").isArray()
                ? ((ArrayNode) updated.get("cancellation_history")).deepCopy() : NODES.arrayNode();
        boolean alreadyRecorded = false;
        for (JsonNode h : history) {
            if (Objects.equals(text(h, "agentCanTxnId"), agentCanTxnId)) {
                alreadyRecorded = true;
                break;
            }
        }
        if (!alreadyRecorded) {
            ObjectNode entry = NODES.objectNode();
            entry.put("cancelled_at", now.toString());
            entry.put("agentCanTxnId", agentCanTxnId);
            entry.put("psgnToken", psgnToken);
            entry.set("refundAmount", nullSafe(refundAmount));
            entry.set("cancellationCharges", nullSafe(charges));
            ObjectNode response = NODES.objectNode();
            response.set("success", nullSafe(irctcResp.get("success")));
            response.set("refundAmount", nullSafe(refundAmount));
            response.set("cancellationCharges", nullSafe(charges));
            response.set("pnrNo", nullSafe(irctcResp.get("pnrNo")));
            entry.set("response", response);
            history.add(entry);
        }
        updated.set("cancellation_history", history);
        updated.put("txnId", reservationId);
        updated.put("reservationId", reservationId);

        if (pnrPassengers != null && pnrPassengers.isArray() && !pnrPassengers.isEmpty() && key != null) {
            ArrayNode original = updated.get(key).isArray() ? (ArrayNode) updated.get(key) : NODES.arrayNode();
            ArrayNode merged = NODES.arrayNode();
            for (int i = 0; i < pnrPassengers.size(); i++) {
                ObjectNode base = i < original.size() && original.get(i).isObject()
                        ? ((ObjectNode) original.get(i)).deepCopy() : NODES.objectNode();
                JsonNode fresh = pnrPassengers.get(i);
                if (fresh.isObject()) {
                    fresh.fields().forEachRemaining(e -> base.set(e.getKey(), e.getValue()));
                }
                merged.add(base);
            }
            updated.set(key, merged);
        }

        List<String> statuses = new ArrayList<>();
        JsonNode finalPassengers = key != null && updated.get(key) != null && updated.get(key).isArray()
                ? updated.get(key) : NODES.arrayNode();
        finalPassengers.forEach(p -> statuses.add(text(p, "currentStatus")));

        String newStatus;
        if (!statuses.isEmpty()) {
            boolean all = statuses.stream().allMatch("CAN"::equals);
            boolean any = statuses.stream().anyMatch("CAN"::equals);
            newStatus = all ? CancellationConstants.BOOKING_CANCELLED
                    : any ? CancellationConstants.BOOKING_PARTIALLY_CANCELLED : currentStatus;
        } else {
            long yes = psgnToken.chars().filter(c -> c == 'Y').count();
            newStatus = yes == psgnToken.length() ? CancellationConstants.BOOKING_CANCELLED
                    : yes > 0 ? CancellationConstants.BOOKING_PARTIALLY_CANCELLED : currentStatus;
        }
        long cancelled = statuses.stream().filter("CAN"::equals).count();
        return new Applied(updated, statuses, newStatus, cancelled);
    }
}
