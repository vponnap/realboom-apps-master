package com.rider.rideservice.client.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Local mirror of Rider_NMS's {@code com.railcab.nms.application.dto.NotificationRequest} —
 * kept in this service (no Gradle dependency on the NMS module, per NMS's own
 * NMS_DTO_CONTRACTS.md / NMS_INTEGRATION.md convention) and trimmed to the fields this
 * service actually populates.
 *
 * <p>Recipient identification: this service only has {@code customerId}/{@code driverId}
 * on hand (no phone number or email address), so every notification here is addressed via
 * {@code userIds} — NMS falls back to an internal device-token lookup by user id for the
 * FCM_PUSH channel, and IN_APP delivery is keyed by user id directly. SMS/EMAIL channels
 * would need {@code toPhone}/{@code toEmail}, which is a known gap (see RideService javadoc
 * at each notify() call site) rather than something faked here.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class NotificationRequest {

    /** Event key whose active NMS templates drive this dispatch, e.g. "DRIVER_ASSIGNED". */
    private String event;

    /** Template variable substitutions, matching {{key}} placeholders in the NMS template body. */
    private Map<String, String> variables;

    /** Target user ids (IN_APP channel; also the FCM_PUSH device-token lookup fallback). */
    private List<String> userIds;

    /** Single destination phone number for the SMS channel (e.g. a customer's emergency contact); omitted when null. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String toPhone;

    /** Origin: the service asking for this notification, e.g. "rider-ride". Optional. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String sourceService;

    /** Origin: event/template code of the caller. Optional. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String eventCode;

    /** Origin: id of the user whose action triggered the notification. Optional. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String triggeringUserId;

    /** Origin: type of the entity the notification is about. Optional. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String entityType;

    /** Origin: id of that entity. Optional. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String entityId;

    /**
     * Channel override (NMS {@code NotificationChannel} names such as FCM_PUSH, IN_APP, SMS, VOICE): only these are
     * attempted. Omitted when null, so NMS tries every channel with an active template.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<String> channels;
}
