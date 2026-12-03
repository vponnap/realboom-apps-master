package com.railcab.uam.util;

import com.railcab.uam.helper.RegionalPreference;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class RegionalPreferenceAttributeConverter extends AbstractJsonAttributeConverter<RegionalPreference> {
    public RegionalPreferenceAttributeConverter() {
        super(RegionalPreference.class);
    }
}
