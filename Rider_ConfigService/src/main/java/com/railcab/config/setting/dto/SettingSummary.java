package com.railcab.config.setting.dto;

/** One row of the settings list. {@code effectiveGlobal} is the global value or, without one, the default. */
public record SettingSummary(DefinitionView definition, ValueView globalValue, String effectiveGlobal,
                             long cityOverrideCount) {
}
