package com.rider.customerservice.customer.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import com.railcab.phone.PhoneNumbers;

/**
 * Phone-number handling for customer profiles: numbers of any country are held in E.164 ({@code +919876543210}) when
 * written, while rows saved earlier hold the bare national number, so comparisons and lookups try every written form.
 */
public final class CustomerPhones {

    private CustomerPhones() {
    }

    /**
     * The form a phone number is stored in: E.164 when it parses (a bare number is read in the default region), the
     * trimmed text when it does not, and null for a blank value.
     */
    public static String canonical(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return PhoneNumbers.toE164(raw).orElse(raw.trim());
    }

    /** True when both texts are the same valid number, whichever way each is written. */
    public static boolean sameNumber(String first, String second) {
        Optional<String> a = PhoneNumbers.toE164(first);
        return a.isPresent() && a.equals(PhoneNumbers.toE164(second));
    }

    /**
     * True when {@code isHeld} reports any written form of the number as already held. A text that is not a valid number
     * is checked as given.
     */
    public static boolean heldInAnyForm(String raw, Predicate<String> isHeld) {
        List<String> variants = PhoneNumbers.parse(raw).map(p -> {
            List<String> forms = new ArrayList<>(List.of(p.e164(), p.e164().substring(1)));
            // The bare national number is a candidate only for the default region's numbers: for another country it
            // could collide with an unrelated default-region number.
            if (p.region().equals(PhoneNumbers.defaultRegion())) {
                forms.add(p.nationalNumber());
            }
            return forms;
        }).orElse(List.of());
        if (variants.isEmpty()) {
            return raw != null && !raw.isBlank() && isHeld.test(raw.trim());
        }
        return variants.stream().anyMatch(isHeld);
    }
}
