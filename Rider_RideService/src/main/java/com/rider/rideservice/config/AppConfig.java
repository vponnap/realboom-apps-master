package com.rider.rideservice.config;

import com.fasterxml.jackson.databind.InjectableValues;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.time.RideTimeConstants;
import com.rider.rideservice.time.RideTimeProperties;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({RideServiceProperties.class, ShareLinkProperties.class})
public class AppConfig {

    /**
     * Registers JavaTimeModule and turns off numeric timestamps, so LocalDateTime fields (createdAt, timestamp, etc.)
     * serialize as ISO-8601 text. Without the second step they come out as [2026,10,10,22,11,13,92248422], which
     * Admin, DriverEarnings and the mobile apps (all expecting a string) cannot read.
     */
    @Bean
    public ObjectMapper objectMapper(RideTimeProperties timeProperties) {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // The legacy zone for LegacyZoneLocalDateTimeDeserializer (only the fields annotated with it).
        mapper.setInjectableValues(new InjectableValues.Std()
                .addValue(RideTimeConstants.LEGACY_ZONE_INJECTABLE_KEY, timeProperties.zone()));
        return mapper;
    }
}
