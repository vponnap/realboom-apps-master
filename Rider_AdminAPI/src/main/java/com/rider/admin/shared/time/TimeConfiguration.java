package com.rider.admin.shared.time;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;

/** Clock and zone beans bound to {@code railcab.time.*}, so no code depends on the JVM default zone. */
@Configuration
public class TimeConfiguration {

    /** Clock pinned to the legacy business zone; inject it wherever "now" or the business day is needed. */
    @Bean(TimeConstants.LEGACY_CLOCK_BEAN)
    public Clock legacyClock(RailcabTimeProperties properties) {
        return Clock.system(resolve(properties.getLegacyZone(), TimeConstants.PROPERTY_PREFIX + ".legacy-zone"));
    }

    /** Zone in which zone-less timestamps from UAM are read. */
    @Bean(TimeConstants.UAM_SOURCE_ZONE_BEAN)
    public ZoneId uamSourceZone(RailcabTimeProperties properties) {
        return resolve(properties.getUamSourceZone(), TimeConstants.PROPERTY_PREFIX + ".uam-source-zone");
    }

    /** Parses an IANA zone id; fails fast and names the property when the id is unknown. */
    public static ZoneId resolve(String zoneId, String property) {
        try {
            return ZoneId.of(zoneId.trim());
        } catch (DateTimeException | NullPointerException e) {
            throw new IllegalStateException("Invalid time zone '" + zoneId + "' for " + property
                    + " (use an IANA id such as Asia/Kolkata or UTC)", e);
        }
    }
}
