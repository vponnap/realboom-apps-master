package com.rider.pricingservice.domain;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.List;

/** Stores a polygon ([[lat, lng], ...]) as a JSON array in a single TEXT column. */
@Converter
public class PolygonCoordinatesConverter implements AttributeConverter<List<double[]>, String> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<double[]>> TYPE = new TypeReference<>() { };

    @Override
    public String convertToDatabaseColumn(List<double[]> attribute) {
        try {
            return MAPPER.writeValueAsString(attribute == null ? List.of() : attribute);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise polygon coordinates", e);
        }
    }

    @Override
    public List<double[]> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return MAPPER.readValue(dbData, TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored polygon coordinates are not valid JSON", e);
        }
    }
}
