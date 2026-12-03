package com.railcab.reports.setup.reportsconfig.model;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * ReportHeaders represents the configurable headers and field mappings for a report.
 * 
 * This class is typically used when generating dynamic reports where up to five
 * user-defined fields (UF1 to UF5) are included. Each field has a display header
 * (shown in the report) and a corresponding field name (data source key).
 * 
 * Annotations:
 * - @Data: Lombok annotation to generate getters, setters, toString, equals, and hashCode.
 * - @NoArgsConstructor: Lombok generates a no-argument constructor.
 * - @AllArgsConstructor: Lombok generates a constructor with all fields as arguments.
 * - @JsonInclude(JsonInclude.Include.NON_NULL): Excludes null values when serializing to JSON.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportHeaders {

    /** Display header for User Field 1 */
    private String uf1HeaderName;

    /** Corresponding field name for User Field 1 */
    private String uf1FieldName;

    /** Display header for User Field 2 */
    private String uf2HeaderName;

    /** Corresponding field name for User Field 2 */
    private String uf2FieldName;

    /** Display header for User Field 3 */
    private String uf3HeaderName;

    /** Corresponding field name for User Field 3 */
    private String uf3FieldName;

    /** Display header for User Field 4 */
    private String uf4HeaderName;

    /** Corresponding field name for User Field 4 */
    private String uf4FieldName;

    /** Display header for User Field 5 */
    private String uf5HeaderName;

    /** Corresponding field name for User Field 5 */
    private String uf5FieldName;
}

