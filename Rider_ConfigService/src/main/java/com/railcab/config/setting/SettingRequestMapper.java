package com.railcab.config.setting;

import java.time.Instant;
import java.time.format.DateTimeParseException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.common.ConfigException;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.dto.ChangeOutcomeView;

/** Converts request fields to service inputs and service outcomes to API answers. */
@Component
public class SettingRequestMapper {

    /**
     * Text of a JSON value: strings as they are, numbers and booleans as their JSON text, objects and arrays as
     * compact JSON. Null/absent gives null.
     */
    public String valueText(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            return null;
        }
        return value.isTextual() ? value.asText() : value.toString();
    }

    /** Parses an optional ISO-8601 instant. */
    public Instant instant(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new ConfigException("effectiveFrom must be an ISO-8601 instant such as 2026-11-01T00:00:00Z");
        }
    }

    public ChangeOutcomeView view(ChangeOutcome outcome) {
        return new ChangeOutcomeView(outcome.status().name(), outcome.version(), outcome.changeRequestId(),
                outcome.effectiveFrom());
    }

    /** 202 while waiting for approval, 200 otherwise. */
    public HttpStatus httpStatus(ChangeOutcome outcome) {
        return outcome.status() == ChangeOutcome.Status.PENDING_APPROVAL ? HttpStatus.ACCEPTED : HttpStatus.OK;
    }
}
