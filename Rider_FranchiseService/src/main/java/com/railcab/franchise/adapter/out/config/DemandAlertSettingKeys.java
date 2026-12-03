package com.railcab.franchise.adapter.out.config;

/** Keys of the demand alert's settings in Rider_ConfigService (config-definitions.json, category "Franchise demand"). */
final class DemandAlertSettingKeys {

    static final String THRESHOLD = "franchise.demandAlert.threshold";
    static final String WINDOW_DAYS = "franchise.demandAlert.windowDays";
    static final String REPEAT_DAYS = "franchise.demandAlert.repeatDays";
    static final String RECIPIENTS = "franchise.demandAlert.recipients";

    private DemandAlertSettingKeys() {
    }
}
