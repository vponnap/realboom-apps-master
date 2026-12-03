package com.railcab.train.search.dto;

/**
 * One entry of the berth-type dropdown offered for a class/quota.
 *
 * @param code  IRCTC berth code (LB, MB, UB, ...)
 * @param label display label
 */
public record BerthTypeOption(String code, String label) {
}
