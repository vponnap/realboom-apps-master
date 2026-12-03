package com.railcab.config.setting.model;

/** State of a stored value row. */
public enum ValueStatus {
    /** The value is in force. */
    ACTIVE,
    /** Nothing is in force yet; only a pending change exists. */
    SCHEDULED
}
