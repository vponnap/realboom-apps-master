package com.fooddelivery.customer.sales.adapter.out;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Turns a restaurant's city into the city code the franchise ledger scopes plans by: the
 * restaurant's explicit {@code cityCode} when set, otherwise its city name upper-cased with
 * non-alphanumerics as underscores (e.g. "New Delhi" → {@code NEW_DELHI}), capped at the ledger's
 * 20 characters.
 */
public final class CityCodes {

  /** The ledger's {@code cityCode} column limit. */
  static final int MAX_LENGTH = 20;

  private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^A-Z0-9]+");
  private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");

  private CityCodes() {}

  /** The city code, or null when neither is set. */
  public static String of(String cityCode, String cityName) {
    String source = cityCode != null && !cityCode.isBlank() ? cityCode : cityName;
    if (source == null || source.isBlank()) {
      return null;
    }
    String code =
        EDGE_UNDERSCORES
            .matcher(
                NON_ALPHANUMERIC.matcher(source.trim().toUpperCase(Locale.ROOT)).replaceAll("_"))
            .replaceAll("");
    if (code.isEmpty()) {
      return null;
    }
    return code.length() > MAX_LENGTH ? code.substring(0, MAX_LENGTH) : code;
  }
}
