package com.railcab.franchise.domain.demand;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Reads the comma-separated recipient list of the demand alert: trimmed, lower case, without repeats or malformed entries. */
public final class DemandAlertRecipients {

    private static final Pattern EMAIL = Pattern.compile("^[^\\s@,;]+@[^\\s@,;]+\\.[^\\s@,;]+$");

    private DemandAlertRecipients() {
    }

    /** The addresses in {@code text} (commas or semicolons between them), at most {@link DemandConstants#ALERT_MAX_RECIPIENTS}. */
    public static List<String> parse(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        Set<String> found = new LinkedHashSet<>();
        for (String part : text.split("[,;]")) {
            String email = part.trim().toLowerCase(Locale.ROOT);
            if (EMAIL.matcher(email).matches() && found.size() < DemandConstants.ALERT_MAX_RECIPIENTS) {
                found.add(email);
            }
        }
        return List.copyOf(found);
    }
}
