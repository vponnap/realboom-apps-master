package com.railcab.config.vehicle;

import java.util.regex.Pattern;

/** Fixed rules of the vehicle-type catalogue (V12). Values that differ per deployment are not here. */
public final class VehicleTypeConstants {

    private VehicleTypeConstants() {
    }

    /** Smallest and largest passenger count a type may seat; mirrors the V12 check constraint. */
    public static final int MIN_CAPACITY = 1;
    public static final int MAX_CAPACITY = 20;

    /** A code is upper case letters, digits and underscores, starting with a letter; it is never renamed once used. */
    public static final Pattern CODE_PATTERN = Pattern.compile("[A-Z][A-Z0-9_]{1,29}");

    public static final int NAME_MAX_LENGTH = 60;
    public static final int ICON_MAX_LENGTH = 40;
}
