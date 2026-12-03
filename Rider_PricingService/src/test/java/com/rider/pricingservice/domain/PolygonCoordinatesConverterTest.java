package com.rider.pricingservice.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PolygonCoordinatesConverterTest {

    private final PolygonCoordinatesConverter converter = new PolygonCoordinatesConverter();

    @Test
    void roundTripsCoordinates() {
        String json = converter.convertToDatabaseColumn(List.of(new double[]{17.5, 78.25}, new double[]{1, 2}));

        assertThat(json).isEqualTo("[[17.5,78.25],[1.0,2.0]]");
        List<double[]> back = converter.convertToEntityAttribute(json);
        assertThat(back).hasSize(2);
        assertThat(back.get(0)).containsExactly(17.5, 78.25);
    }

    @Test
    void nullAttributeIsStoredAsEmptyArray() {
        assertThat(converter.convertToDatabaseColumn(null)).isEqualTo("[]");
    }

    @Test
    void nullOrBlankColumnReadsAsEmptyMutableList() {
        assertThat(converter.convertToEntityAttribute(null)).isEmpty();
        List<double[]> blank = converter.convertToEntityAttribute("  ");
        blank.add(new double[]{1, 2});
        assertThat(blank).hasSize(1);
    }

    @Test
    void corruptJsonFailsLoudly() {
        assertThatThrownBy(() -> converter.convertToEntityAttribute("{not json"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not valid JSON");
    }
}
