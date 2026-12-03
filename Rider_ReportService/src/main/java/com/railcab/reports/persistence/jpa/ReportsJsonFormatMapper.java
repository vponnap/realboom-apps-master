package com.railcab.reports.persistence.jpa;

import org.hibernate.type.format.jackson.JacksonJsonFormatMapper;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * JSON mapping for the nested and variable structures stored in {@code jsonb} columns (report specifications, template
 * and system configurations, job requests, ...). Dates are written as ISO-8601 strings and unknown properties are
 * ignored, so a document written by an older version still loads.
 */
public final class ReportsJsonFormatMapper {

    private ReportsJsonFormatMapper() {
    }

    /** The mapper Hibernate uses for every {@code @JdbcTypeCode(SqlTypes.JSON)} attribute. */
    public static JacksonJsonFormatMapper create() {
        return new JacksonJsonFormatMapper(objectMapper());
    }

    static ObjectMapper objectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }
}
