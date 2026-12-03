package com.railcab.franchise.domain.fee;

/** A money value is either a fixed amount or a share (basis points) of a base amount. */
public enum FeeValueType {
    FIXED,
    PERCENTAGE
}
