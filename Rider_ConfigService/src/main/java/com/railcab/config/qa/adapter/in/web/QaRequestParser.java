package com.railcab.config.qa.adapter.in.web;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaValidationException;

/** Reads a request body (sent as text, so that its size can be checked first) into a request record. */
final class QaRequestParser {

    private QaRequestParser() {
    }

    /**
     * Parses a JSON object body.
     *
     * @param mapper   the application's JSON mapper
     * @param body     the raw body
     * @param maxBytes largest accepted size
     * @param type     the request record
     * @throws QaValidationException when the body is too large, not JSON, or has fields of the wrong type
     */
    static <T> T parse(ObjectMapper mapper, String body, int maxBytes, Class<T> type) {
        if (body.length() > maxBytes || body.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw new QaValidationException(List.of(QaConstants.DEFAULT_FIELD + ": larger than " + maxBytes + " bytes"));
        }
        T parsed;
        try {
            parsed = mapper.readValue(body, type);
        } catch (JsonProcessingException | RuntimeException ex) {
            throw new QaValidationException(List.of(QaConstants.DEFAULT_FIELD + ": must be a JSON object with valid field types"));
        }
        if (parsed == null) {
            throw new QaValidationException(List.of(QaConstants.DEFAULT_FIELD + ": must be a JSON object"));
        }
        return parsed;
    }
}
