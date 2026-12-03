package com.rider.onboardingservice.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * A single field within a {@link SchemaStep}. This is both the persisted JSON shape
 * (embedded inside OnboardingSchemaEntity#definition) and the REST request/response shape
 * — no separate mapping layer, per the spec.
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SchemaField {
    private String key;
    private String label;
    private FieldType type;
    private boolean required;
    /** Only meaningful when {@link #type} is SELECT. */
    private List<String> options;
    /** Only meaningful when {@link #type} is SELECT: where the options come from when the form is served. Null means the
     *  stored {@link #options}; {@code CONFIG_VEHICLE_TYPES} means the organization's active vehicle types from
     *  Rider_ConfigService (see VehicleTypeOptionsService), the stored options then only being used while that lookup is
     *  switched off. */
    private String optionsSource;
    /** Display name of each option code, filled in only when the form is served from a dynamic {@link #optionsSource}. */
    private Map<String, String> optionLabels;
    /** Only meaningful when {@link #type} is DOCUMENT — the DMS-style document category this field maps to. */
    private String documentCategory;
    /** Only meaningful when {@link #type} is DOCUMENT — optional Rider_DMS document type code (e.g. DRIVER_AADHAAR) whose
     *  rule (formats, size, retention, verification) the upload must satisfy. When set, {@link #documentCategory} must be
     *  that type's category, because DMS refuses a named type filed under another category. Null on forms authored before
     *  document types existed; those uploads keep using the category rule. */
    private String documentType;

    /** Custom regex overriding the type's built-in default (PHONE/EMAIL) — see
     *  OnboardingSubmissionService#builtInPatternFor. Only enforced for TEXT if explicitly set
     *  (TEXT has no built-in default of its own). */
    private String pattern;
    /** Shown instead of the generic per-rule message when {@link #pattern} (or a type's
     *  built-in default) fails to match. */
    private String patternErrorMessage;
    /** Range check for NUMBER/CURRENCY — either bound may be left null. */
    private Double minValue;
    private Double maxValue;
    /** Length check for TEXT/PHONE/EMAIL — either bound may be left null. */
    private Integer minLength;
    private Integer maxLength;
}
