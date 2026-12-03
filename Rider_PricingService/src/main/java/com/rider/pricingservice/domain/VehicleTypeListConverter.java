package com.rider.pricingservice.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stores a zone's vehicle types as a comma list ({@code BIKE,AUTO}) in {@code geo_zones.vehicle_types}; an empty list
 * is stored as NULL (every vehicle type).
 */
@Converter
public class VehicleTypeListConverter implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return null;
        }
        return String.join(PricingConstants.VEHICLE_TYPES_SEPARATOR, attribute);
    }

    @Override
    public List<String> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.stream(dbData.split(PricingConstants.VEHICLE_TYPES_SEPARATOR))
                .map(String::trim).filter(s -> !s.isEmpty()).toList());
    }
}
