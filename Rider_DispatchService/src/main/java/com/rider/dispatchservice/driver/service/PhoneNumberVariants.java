package com.rider.dispatchservice.driver.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.railcab.phone.PhoneNumbers;

/**
 * Phone matching for driver lookups. The drivers table stores {@code phone_number} verbatim as each writer supplied it
 * (older rows are bare national numbers, newer ones E.164), so the same number may be stored as {@code 9876543210},
 * {@code +919876543210}, {@code 919876543210} or {@code 09876543210}. Rather than rewriting stored data, lookups expand
 * the input into every spelling a row may hold and match any of them exactly.
 *
 * <p>Candidates, in priority order: the trimmed input; for a number that parses (a bare number is read in the default
 * region, see {@link PhoneNumbers#defaultRegion()}) its national number, E.164 form and digits-with-country-code form;
 * the {@code 0}-prefixed national number older rows hold; and the bare digit string. The national and
 * {@code 0}-prefixed forms are candidates only for numbers of the default region: for another country they could collide
 * with an unrelated number of the default region that has the same digits. Input that is not a valid number matches only
 * on the trimmed text and its digit string.
 */
public final class PhoneNumberVariants {

    private PhoneNumberVariants() {
    }

    /** Ordered, de-duplicated candidate spellings (most preferred first); empty for blank input. */
    public static List<String> of(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        String trimmed = raw.trim();
        String digits = trimmed.replaceAll("\\D", "");
        Set<String> out = new LinkedHashSet<>();
        out.add(trimmed);
        PhoneNumbers.parse(trimmed).ifPresent(p -> {
            boolean defaultRegion = p.region().equals(PhoneNumbers.defaultRegion());
            if (defaultRegion) {
                out.add(p.nationalNumber());
            }
            out.add(p.e164());
            out.add(p.e164().substring(1));
            if (defaultRegion) {
                out.add("0" + p.nationalNumber());
            }
        });
        if (!digits.isEmpty()) {
            out.add(digits);
        }
        return new ArrayList<>(out);
    }
}
