package com.rider.admin.integration.uam;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Just the fields AdminAPI's UAM identity-lookup integration needs from UAM's UamUser.
 * Field-for-field mirror of Rider_NMS's {@code com.railcab.nms.application.dto.UamUserSummary}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UamUserSummary(
        String id,
        String userName,
        String email,
        PhoneNumber phoneNumber,
        List<String> roles,
        String status,
        Boolean active
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PhoneNumber(String countryCode, String number) {
        public String concatenated() {
            String cc = countryCode != null ? countryCode : "";
            String num = number != null ? number : "";
            return (cc + num).replaceAll("[^0-9]", "");
        }
    }
}
