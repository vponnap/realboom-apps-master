package com.railcab.config.setting.dto;

import java.util.List;

/** One setting with its global value, every city override and the latest changes. */
public record SettingDetail(DefinitionView definition, ValueView globalValue, String effectiveGlobal,
                            List<ValueView> cityOverrides, List<HistoryView> recentChanges) {
}
