package com.railcab.config.setting;

import org.springframework.stereotype.Component;

import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.setting.dto.DefinitionView;
import com.railcab.config.setting.dto.HistoryView;
import com.railcab.config.setting.dto.PendingView;
import com.railcab.config.setting.dto.ValueView;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.config.setting.persistence.ConfigValue;
import com.railcab.config.setting.persistence.ConfigValueHistory;

/** Maps entities to the admin response records. */
@Component
public class SettingViewMapper {

    public DefinitionView definition(ConfigDefinition d) {
        return new DefinitionView(d.getSettingKey(), d.getValueType(), d.getDefaultValue(), d.getMinValue(),
                d.getMaxValue(), ConfigValueValidator.enumValues(d), d.getUnit(), d.getCategory(), d.getDescription(),
                d.getRisk(), d.isCityOverridable(), d.getOwnerService(), d.isActive(), d.getWave(), d.getConsumerReadiness(),
                d.isSeedDefault());
    }

    public ValueView value(ConfigValue v) {
        if (v == null) {
            return null;
        }
        PendingView pending = v.hasPending() ? new PendingView(
                v.getPendingAction() == null ? null : v.getPendingAction().name(), v.getPendingValue(),
                v.getPendingEffectiveFrom(), v.getPendingReason(), v.getPendingMaker(), v.getPendingChangeRequestId()) : null;
        return new ValueView(v.getScopeType().name(), v.getScopeType() == ScopeType.CITY ? v.getScopeId() : null,
                v.getValue(), v.getVersion(), v.getStatus().name(), v.getEffectiveFrom(), v.getSetBy(), v.getReason(),
                pending);
    }

    public HistoryView history(ConfigValueHistory h) {
        return new HistoryView(h.getId(), h.getSettingKey(), h.getScopeType().name(),
                h.getScopeType() == ScopeType.CITY ? h.getScopeId() : null, h.getVersion(), h.getOldValue(),
                h.getNewValue(), h.getAction().name(), h.getReason(), h.getMaker(), h.getChecker(),
                h.getChangeRequestId(), h.getEffectiveFrom(), h.getCreatedAt());
    }
}
