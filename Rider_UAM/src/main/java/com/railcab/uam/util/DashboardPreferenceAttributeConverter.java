package com.railcab.uam.util;

import com.railcab.uam.helper.DashboardPreference;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class DashboardPreferenceAttributeConverter extends AbstractJsonAttributeConverter<DashboardPreference> {
    public DashboardPreferenceAttributeConverter() {
        super(DashboardPreference.class);
    }
}
