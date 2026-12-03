package com.railcab.uam.util;

import com.railcab.uam.helper.AccessibilityPreference;
import jakarta.persistence.Converter;

@Converter(autoApply = false)
public class AccessibilityPreferenceAttributeConverter extends AbstractJsonAttributeConverter<AccessibilityPreference> {
    public AccessibilityPreferenceAttributeConverter() {
        super(AccessibilityPreference.class);
    }
}
