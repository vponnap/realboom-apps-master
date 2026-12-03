package com.rider.rideservice.time;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Tolerant inbound {@link LocalDateTime}: zone-less ISO text is kept as written (legacy zone), text
 * ending in {@code Z} or carrying an offset such as {@code +05:30} is converted to the legacy zone's
 * wall-clock. Anything else is left to the stock deserializer, so what was rejected before is still a 400. Applied only with {@code @JsonDeserialize} on the
 * request fields that need it. The zone comes from the mapper's injectable values (set in AppConfig).
 */
public class LegacyZoneLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (parser.currentToken() != JsonToken.VALUE_STRING) {
            // arrays, numbers and nulls keep the stock behaviour
            return LocalDateTimeDeserializer.INSTANCE.deserialize(parser, context);
        }
        String text = parser.getText().trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LegacyZoneTime.parseDateTime(text, zone(context));
        } catch (DateTimeException e) {
            // not an offset form we handle: the stock deserializer decides (accepts or reports the 400)
            return LocalDateTimeDeserializer.INSTANCE.deserialize(parser, context);
        }
    }

    private static ZoneId zone(DeserializationContext context) throws IOException {
        Object injected = null;
        try {
            injected = context.findInjectableValue(RideTimeConstants.LEGACY_ZONE_INJECTABLE_KEY, null, null);
        } catch (com.fasterxml.jackson.databind.exc.InvalidDefinitionException e) {
            // mapper built without injectable values (plain tests): fall back to the default zone
        }
        return injected instanceof ZoneId zone ? zone : ZoneId.of(RideTimeConstants.DEFAULT_LEGACY_ZONE);
    }
}
