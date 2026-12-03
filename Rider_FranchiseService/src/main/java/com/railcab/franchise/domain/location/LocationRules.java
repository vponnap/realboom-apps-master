package com.railcab.franchise.domain.location;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.railcab.franchise.domain.FranchiseException;

/** The rules every place must keep, shared by the screen's create and update and by the import. Pure: no storage. */
public final class LocationRules {

    private static final Pattern COUNTRY = Pattern.compile("^[A-Za-z]{2}$");
    /** An Indian pincode: six digits, the first of them not zero. */
    private static final Pattern INDIAN_PINCODE = Pattern.compile("^[1-9][0-9]{5}$");
    private static final String INDIA = "IN";

    private LocationRules() {
    }

    /** The country code upper-cased. @throws FranchiseException (INVALID) when it is not a two-letter code */
    public static String country(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (!COUNTRY.matcher(trimmed).matches()) {
            throw FranchiseException.invalid("The country must be a two-letter ISO code");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    /** The type named, or INVALID listing the allowed ones. */
    public static LocationType type(String value) {
        return LocationType.parse(value).orElseThrow(() -> FranchiseException.invalid("The type must be one of "
                + String.join(", ", java.util.Arrays.stream(LocationType.values()).map(Enum::name).toList())));
    }

    /** The code trimmed. @throws FranchiseException (INVALID) when blank, too long or holding control characters */
    public static String code(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw FranchiseException.invalid("The code is required");
        }
        if (trimmed.length() > LocationConstants.MAX_CODE_LENGTH) {
            throw FranchiseException.invalid("The code can have at most " + LocationConstants.MAX_CODE_LENGTH + " characters");
        }
        if (trimmed.chars().anyMatch(Character::isISOControl)) {
            throw FranchiseException.invalid("The code cannot contain control characters");
        }
        return trimmed;
    }

    /**
     * The code trimmed, and for a PINCODE in India also checked to be a six-digit pincode. A null type or country (one that could not be
     * read) skips the format check, so the error shown is the type's or country's own.
     *
     * @throws FranchiseException (INVALID) when the code is not valid for the place
     */
    public static String codeFor(LocationType type, String country, String value) {
        String code = code(value);
        if (type == LocationType.PINCODE && INDIA.equalsIgnoreCase(country) && !INDIAN_PINCODE.matcher(code).matches()) {
            throw FranchiseException.invalid("A pincode in India has six digits and does not start with 0");
        }
        return code;
    }

    /** The name trimmed. @throws FranchiseException (INVALID) when blank, too long or holding control characters */
    public static String name(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw FranchiseException.invalid("The name is required");
        }
        if (trimmed.length() > LocationConstants.MAX_NAME_LENGTH) {
            throw FranchiseException.invalid("The name can have at most " + LocationConstants.MAX_NAME_LENGTH + " characters");
        }
        if (trimmed.chars().anyMatch(Character::isISOControl)) {
            throw FranchiseException.invalid("The name cannot contain control characters");
        }
        return trimmed;
    }

    /** The display order, 0 when none is given. */
    public static int sortOrder(Integer value) {
        int order = value == null ? 0 : value;
        if (order < 0 || order > LocationConstants.MAX_SORT_ORDER) {
            throw FranchiseException.invalid("The display order must be between 0 and " + LocationConstants.MAX_SORT_ORDER);
        }
        return order;
    }

    /**
     * Checks that a place of {@code type} in {@code country} may sit under {@code parent}: the parent's type is one this type accepts
     * and it is in the same country. A null parent is fine (the parent may be unknown).
     */
    public static void checkParent(LocationType type, String country, LocationType parentType, String parentCountry) {
        if (parentType == null) {
            return;
        }
        if (!type.acceptsParent(parentType)) {
            throw FranchiseException.invalid("A " + type + " cannot be under a " + parentType + "; allowed parents: "
                    + (type.allowedParents().isEmpty() ? "none (it sits directly under the country)"
                            : String.join(", ", type.allowedParents().stream().map(Enum::name).toList())));
        }
        if (!country.equalsIgnoreCase(parentCountry)) {
            throw FranchiseException.invalid("The parent must be in the same country");
        }
    }

    /**
     * Refuses a parent that is the place itself or has the place among its ancestors, so a chain of places never loops.
     *
     * @param parentChain the new parent and the places above it, {@code [parent, grandparent...]}
     */
    public static void checkNoCycle(String id, List<Location> parentChain) {
        if (id != null && parentChain.stream().anyMatch(l -> id.equals(l.id()))) {
            throw FranchiseException.invalid("A place cannot be placed under itself or under one of its own sub-places");
        }
    }

    /** The form of a name two places are compared by: trimmed, inner spaces collapsed, lower case. */
    public static String nameKey(String name) {
        return name == null ? "" : name.trim().replaceAll("\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    /** The error for a place that repeats the type and name of {@code existing} under the same parent (or country). */
    public static FranchiseException duplicateName(LocationType type, String name, String parentName, String existingCode) {
        String where = parentName == null ? LocationConstants.DUPLICATE_UNDER_COUNTRY : LocationConstants.DUPLICATE_UNDER_PARENT_PREFIX + parentName;
        return FranchiseException.conflict(java.text.MessageFormat.format(LocationConstants.DUPLICATE_NAME_MESSAGE.replace("'", "''"),
                type.name().toLowerCase(java.util.Locale.ROOT), name, where, existingCode));
    }
}
