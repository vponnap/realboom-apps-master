package com.railcab.config.qa.domain;

/**
 * One combination found among the test cases of a workspace, for the filter bars.
 *
 * @param module      area
 * @param subModule   screen key or feature file name
 * @param environment environment
 */
public record QaFacetRow(String module, String subModule, String environment) {
}
