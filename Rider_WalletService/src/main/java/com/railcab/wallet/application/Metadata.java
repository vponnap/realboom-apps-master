package com.railcab.wallet.application;

import java.util.LinkedHashMap;
import java.util.Map;

/** Builds metadata and event maps, leaving out null values. */
final class Metadata {

    private Metadata() {
    }

    /**
     * @param keyValues alternating keys (String) and values; pairs with a null value are skipped
     * @return an insertion-ordered map
     */
    static Map<String, Object> of(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("key/value pairs expected");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            if (value != null) {
                map.put((String) keyValues[i], value instanceof Enum<?> e ? e.name() : value);
            }
        }
        return map;
    }
}
