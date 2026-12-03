package com.railcab.train.search.dto;

/**
 * Food option configured by IRCTC for a class/quota.
 *
 * @param optionValue IRCTC option value
 * @param label       short label
 * @param desc        description
 */
public record FoodOption(String optionValue, String label, String desc) {
}
