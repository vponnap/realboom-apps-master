package com.railcab.ims.scanning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.railcab.ims.common.BusinessRuleViolationException;

/**
 * §5.11 FR-SCN-001: "Read and parse GS1-128, GS1 DataMatrix, GS1 QR, EAN-13, UPC-A, ITF-14, and
 * Code 39. Application identifiers 00, 01, 10, 17, 21, 30, 37, 310n are parsed correctly,
 * including variable-length fields with FNC1 separators."
 *
 * <p>Scope: this parses the decoded barcode payload (the string a scanner driver hands up after
 * symbol decoding) — it does not decode camera/laser signal itself, which is a scanner-hardware/
 * driver concern outside an inventory backend. {@link #parseFlatGtin} handles the non-GS1-AI
 * symbologies (EAN-13/UPC-A/ITF-14), which just encode a bare GTIN with no application identifiers
 * at all; Code 39 has no fixed structure and is treated as an opaque string for the caller to
 * interpret in context (e.g. a licence-plate or lot code).
 */
public final class Gs1Parser {

    /** ASCII 29 (Group Separator) — GS1's FNC1, marking the end of a variable-length field. */
    private static final char FNC1 = (char) 29;

    private static final Map<String, Integer> FIXED_LENGTH_AIS = buildFixedLengthAis();
    private static final Set<String> VARIABLE_LENGTH_AIS = Set.of("10", "21", "30", "37");

    private Gs1Parser() {
    }

    private static Map<String, Integer> buildFixedLengthAis() {
        Map<String, Integer> ais = new java.util.HashMap<>();
        ais.put("00", 18); // SSCC
        ais.put("01", 14); // GTIN
        ais.put("17", 6);  // expiry date, YYMMDD
        for (int decimalPlaces = 0; decimalPlaces <= 9; decimalPlaces++) {
            ais.put("310" + decimalPlaces, 6); // net weight in kg, implied decimal point
        }
        return Map.copyOf(ais);
    }

    /** Parses a GS1-128/DataMatrix/QR payload into its application-identifier elements. */
    public static List<Gs1Element> parse(String raw) {
        List<Gs1Element> elements = new ArrayList<>();
        String data = raw;
        int i = 0;
        while (i < data.length()) {
            if (data.charAt(i) == FNC1) {
                i++;
                continue;
            }
            String ai4 = i + 4 <= data.length() ? data.substring(i, i + 4) : null;
            String ai2 = i + 2 <= data.length() ? data.substring(i, i + 2) : null;

            if (ai4 != null && FIXED_LENGTH_AIS.containsKey(ai4)) {
                int len = FIXED_LENGTH_AIS.get(ai4);
                elements.add(readFixed(data, i, ai4, len));
                i += 4 + len;
            } else if (ai2 != null && FIXED_LENGTH_AIS.containsKey(ai2)) {
                int len = FIXED_LENGTH_AIS.get(ai2);
                elements.add(readFixed(data, i, ai2, len));
                i += 2 + len;
            } else if (ai2 != null && VARIABLE_LENGTH_AIS.contains(ai2)) {
                int start = i + 2;
                int end = data.indexOf(FNC1, start);
                if (end == -1) {
                    end = data.length();
                }
                elements.add(new Gs1Element(ai2, data.substring(start, end)));
                i = end < data.length() ? end + 1 : end;
            } else {
                throw new BusinessRuleViolationException("FR-SCN-001",
                        "Unrecognised or malformed GS1 application identifier at position " + i + " in '" + raw + "'");
            }
        }
        return elements;
    }

    private static Gs1Element readFixed(String data, int aiStart, String ai, int valueLength) {
        int valueStart = aiStart + ai.length();
        if (valueStart + valueLength > data.length()) {
            throw new BusinessRuleViolationException("FR-SCN-001",
                    "Truncated fixed-length field for AI " + ai + " in '" + data + "'");
        }
        return new Gs1Element(ai, data.substring(valueStart, valueStart + valueLength));
    }

    /** EAN-13/UPC-A/ITF-14: the whole payload is a bare GTIN, zero-padded to 14 digits. */
    public static String parseFlatGtin(String raw) {
        if (!raw.matches("\\d{12,14}")) {
            throw new BusinessRuleViolationException("FR-SCN-001", "'" + raw + "' is not a valid EAN-13/UPC-A/ITF-14 payload");
        }
        return raw.length() == 14 ? raw : "0".repeat(14 - raw.length()) + raw;
    }
}
