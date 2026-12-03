package com.railcab.searchsync.domain.rules;

import java.util.List;

/**
 * SPI for a transform the built-in set cannot express. Register an implementation as a Spring bean and name it in a
 * field mapping with {@code transform: CUSTOM, custom: <name>}.
 */
public interface ValueTransformer {

    /** The name used in {@code custom:}. */
    String name();

    /** Computes the slot value from the mapping's source values (in order); null means "no value". */
    Object transform(List<Object> sourceValues);
}
