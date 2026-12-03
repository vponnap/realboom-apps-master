package com.railcab.config.definition.model;

/** Whether a change to a setting needs maker-checker approval. */
public enum Risk {
    /** Applies immediately. */
    LOW,
    /** Moves money or limits security: needs maker-checker approval. */
    HIGH
}
