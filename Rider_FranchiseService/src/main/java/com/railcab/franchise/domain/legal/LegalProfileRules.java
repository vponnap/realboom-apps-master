package com.railcab.franchise.domain.legal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.railcab.franchise.domain.legal.LegalProfile.Address;
import com.railcab.franchise.domain.legal.LegalProfile.TaxId;
import com.railcab.franchise.domain.legal.LegalProfileDraft.AddressDraft;
import com.railcab.franchise.domain.legal.LegalProfileDraft.TaxIdDraft;

/**
 * Normalises and validates a legal profile: every string is trimmed (an empty one becomes null), codes are upper-cased, tax id
 * values are upper-cased with all whitespace removed, postal codes are upper-cased. The first broken rule is reported as a
 * {@link LegalProfileValidationException} with the field and a translatable key. Pure: no state, no I/O.
 */
public final class LegalProfileRules {

    private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Pattern REGISTRATION_NUMBER = Pattern.compile(LegalProfileConstants.REGISTRATION_NUMBER_PATTERN);
    private static final Pattern POSTAL_GENERIC = Pattern.compile(LegalProfileConstants.POSTAL_GENERIC_PATTERN);
    private static final Map<String, Pattern> POSTAL_REQUIRED = compile(LegalProfileConstants.POSTAL_REQUIRED_BY_COUNTRY);

    private LegalProfileRules() {
    }

    /**
     * The draft as a valid, normalised profile (not yet saved: no version, time or author).
     *
     * @throws LegalProfileValidationException at the first rule the draft breaks
     */
    public static LegalProfile normalise(LegalProfileDraft draft) {
        if (draft == null) {
            return LegalProfile.empty();
        }
        LegalEntityType entityType = entityType(draft.entityType());
        String legalName = limited(text(draft.legalName()), LegalProfileConstants.MAX_LEGAL_NAME, LegalProfileConstants.FIELD_LEGAL_NAME);
        String tradingName = limited(text(draft.tradingName()), LegalProfileConstants.MAX_TRADING_NAME, LegalProfileConstants.FIELD_TRADING_NAME);
        String registrationNumber = registrationNumber(draft.registrationNumber());
        String registrationCountry = optionalCountry(draft.registrationCountry(), LegalProfileConstants.FIELD_REGISTRATION_COUNTRY);
        boolean taxRegistered = Boolean.TRUE.equals(draft.taxRegistered());
        return new LegalProfile(entityType, legalName, tradingName, registrationNumber, registrationCountry, taxRegistered,
                taxIds(draft.taxIds()), addresses(draft.addresses()), null, null, null);
    }

    /** True when the code is an ISO 3166 alpha-2 country (upper case). */
    public static boolean isCountry(String code) {
        return code != null && ISO_COUNTRIES.contains(code);
    }

    /** Trimmed text, or null when null or blank. */
    static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Trimmed, upper-cased code, or null when null or blank. */
    static String code(String value) {
        String text = text(value);
        return text == null ? null : text.toUpperCase(Locale.ROOT);
    }

    /** A tax id value upper-cased with all whitespace removed, or null when nothing is left. */
    static String taxValue(String value) {
        if (value == null) {
            return null;
        }
        String compact = value.replaceAll(LegalProfileConstants.WHITESPACE_PATTERN, "").toUpperCase(Locale.ROOT);
        return compact.isEmpty() ? null : compact;
    }

    private static LegalEntityType entityType(String value) {
        String code = code(value);
        if (code == null) {
            return null;
        }
        try {
            return LegalEntityType.valueOf(code);
        } catch (IllegalArgumentException e) {
            throw new LegalProfileValidationException(LegalProfileConstants.FIELD_ENTITY_TYPE, LegalProfileConstants.INVALID_ENTITY_TYPE);
        }
    }

    private static String registrationNumber(String value) {
        String text = limited(text(value), LegalProfileConstants.MAX_REGISTRATION_NUMBER, LegalProfileConstants.FIELD_REGISTRATION_NUMBER);
        if (text != null && !REGISTRATION_NUMBER.matcher(text).matches()) {
            throw new LegalProfileValidationException(LegalProfileConstants.FIELD_REGISTRATION_NUMBER,
                    LegalProfileConstants.INVALID_REGISTRATION_NUMBER);
        }
        return text;
    }

    private static String optionalCountry(String value, String field) {
        String code = code(value);
        if (code != null && !isCountry(code)) {
            throw new LegalProfileValidationException(field, LegalProfileConstants.INVALID_COUNTRY);
        }
        return code;
    }

    private static List<TaxId> taxIds(List<TaxIdDraft> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return List.of();
        }
        if (drafts.size() > LegalProfileConstants.MAX_TAX_IDS) {
            throw new LegalProfileValidationException(LegalProfileConstants.FIELD_TAX_IDS, LegalProfileConstants.TOO_MANY_TAX_IDS);
        }
        Set<TaxIdType> seen = EnumSet.noneOf(TaxIdType.class);
        List<TaxId> out = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            String field = LegalProfileConstants.FIELD_TAX_IDS + "[" + i + "]";
            TaxIdDraft draft = drafts.get(i);
            TaxIdType type = taxType(draft == null ? null : draft.type(), field + ".type");
            if (!seen.add(type)) {
                throw new LegalProfileValidationException(field + ".type", LegalProfileConstants.DUPLICATE_TAX_TYPE);
            }
            String value = taxValue(draft.value());
            if (!type.accepts(value)) {
                throw new LegalProfileValidationException(field + ".value", LegalProfileConstants.INVALID_TAX_ID);
            }
            out.add(new TaxId(type, value));
        }
        return Collections.unmodifiableList(out);
    }

    private static TaxIdType taxType(String value, String field) {
        String code = code(value);
        if (code != null) {
            try {
                return TaxIdType.valueOf(code);
            } catch (IllegalArgumentException e) {
                // reported below
            }
        }
        throw new LegalProfileValidationException(field, LegalProfileConstants.INVALID_TAX_TYPE);
    }

    /**
     * There are two kinds and each may appear once, so a third address is always a duplicate or an unknown kind: no separate
     * count limit is needed.
     */
    private static List<Address> addresses(List<AddressDraft> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return List.of();
        }
        Set<AddressKind> seen = EnumSet.noneOf(AddressKind.class);
        List<Address> out = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            String field = LegalProfileConstants.FIELD_ADDRESSES + "[" + i + "]";
            AddressDraft draft = drafts.get(i);
            AddressKind kind = addressKind(draft == null ? null : draft.kind(), field + ".kind");
            if (!seen.add(kind)) {
                throw new LegalProfileValidationException(field + ".kind", LegalProfileConstants.DUPLICATE_ADDRESS_KIND);
            }
            out.add(address(kind, draft, field));
        }
        return Collections.unmodifiableList(out);
    }

    private static AddressKind addressKind(String value, String field) {
        String code = code(value);
        if (code != null) {
            try {
                return AddressKind.valueOf(code);
            } catch (IllegalArgumentException e) {
                // reported below
            }
        }
        throw new LegalProfileValidationException(field, LegalProfileConstants.INVALID_ADDRESS_KIND);
    }

    private static Address address(AddressKind kind, AddressDraft draft, String field) {
        String line1 = limited(required(text(draft.line1()), field + ".line1"), LegalProfileConstants.MAX_ADDRESS_LINE, field + ".line1");
        String line2 = limited(text(draft.line2()), LegalProfileConstants.MAX_ADDRESS_LINE, field + ".line2");
        String city = limited(required(text(draft.city()), field + ".city"), LegalProfileConstants.MAX_CITY, field + ".city");
        String country = required(code(draft.country()), field + ".country");
        if (!isCountry(country)) {
            throw new LegalProfileValidationException(field + ".country", LegalProfileConstants.INVALID_COUNTRY);
        }
        String region = limited(text(draft.region()), LegalProfileConstants.MAX_REGION, field + ".region");
        if (region == null && LegalProfileConstants.REGION_REQUIRED_COUNTRIES.contains(country)) {
            throw new LegalProfileValidationException(field + ".region", LegalProfileConstants.ADDRESS_REQUIRED);
        }
        String postalCode = postalCode(code(draft.postalCode()), country, field + ".postalCode");
        return new Address(kind, line1, line2, city, region, postalCode, country);
    }

    private static String postalCode(String postalCode, String country, String field) {
        limited(postalCode, LegalProfileConstants.MAX_POSTAL_CODE, field);
        boolean valid;
        if (LegalProfileConstants.NO_POSTAL_CODE_COUNTRIES.contains(country)) {
            valid = postalCode == null;
        } else if (POSTAL_REQUIRED.containsKey(country)) {
            valid = postalCode != null && POSTAL_REQUIRED.get(country).matcher(postalCode).matches();
        } else {
            valid = postalCode == null || POSTAL_GENERIC.matcher(postalCode).matches();
        }
        if (!valid) {
            throw new LegalProfileValidationException(field, LegalProfileConstants.INVALID_POSTAL_CODE);
        }
        return postalCode;
    }

    private static String required(String value, String field) {
        if (value == null) {
            throw new LegalProfileValidationException(field, LegalProfileConstants.ADDRESS_REQUIRED);
        }
        return value;
    }

    private static String limited(String value, int max, String field) {
        if (value != null && value.codePointCount(0, value.length()) > max) {
            throw new LegalProfileValidationException(field, LegalProfileConstants.TOO_LONG);
        }
        return value;
    }

    private static Map<String, Pattern> compile(Map<String, String> patterns) {
        Map<String, Pattern> out = new HashMap<>();
        patterns.forEach((country, pattern) -> out.put(country, Pattern.compile(pattern)));
        return Map.copyOf(out);
    }
}
