package com.railcab.config.qa.domain;

/**
 * Which studio cases a query is about; null means "any".
 *
 * @param module    area tag
 * @param subModule sub-module
 * @param suite     REGRESSION or SMOKE
 * @param enabled   switched on or off
 * @param q         text found in the name, case number or path (case-insensitive)
 */
public record QaStudioCaseFilter(String module, String subModule, String suite, Boolean enabled, String q) {

    public static QaStudioCaseFilter all() {
        return new QaStudioCaseFilter(null, null, null, null, null);
    }
}
