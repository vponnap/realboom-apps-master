package com.railcab.franchise.domain.named;

import java.util.Locale;

import com.railcab.franchise.domain.FranchiseException;

/** Turns the name an administrator types into the code a named plan is matched by ("Gold commission" -> GOLD_COMMISSION). */
public final class NamedPlanCodes {

    private NamedPlanCodes() {
    }

    /**
     * The code of a plan: {@code code} when given, else made from {@code name}: upper case, every run of other characters becomes one
     * underscore, no underscore at either end, at most {@link NamedPlanConstants#MAX_CODE_LENGTH} characters.
     *
     * @throws FranchiseException (INVALID) when neither gives a code (for example a name of symbols only)
     */
    public static String codeOf(String code, String name) {
        if (code != null && !code.isBlank()) {
            return code.trim().toUpperCase(Locale.ROOT);
        }
        String made = name == null ? "" : name.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (made.length() > NamedPlanConstants.MAX_CODE_LENGTH) {
            made = made.substring(0, NamedPlanConstants.MAX_CODE_LENGTH).replaceAll("_+$", "");
        }
        if (made.isEmpty()) {
            throw FranchiseException.invalid("A named plan needs a name with letters or digits");
        }
        return made;
    }
}
