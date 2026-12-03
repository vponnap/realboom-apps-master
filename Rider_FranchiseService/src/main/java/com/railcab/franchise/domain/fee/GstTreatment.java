package com.railcab.franchise.domain.fee;

/** Whether GST is already in the stated amount, added on top of it, or does not apply. */
public enum GstTreatment {
    INCLUSIVE,
    EXCLUSIVE,
    NOT_APPLICABLE
}
