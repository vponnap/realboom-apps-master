package com.railcab.reports.setup.reportsconfig.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.JoinType;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JoinConfig {


    @JsonPropertyDescription("Collection to join (e.g., cs002).")
    @NotBlank(message = "fromCollection cannot be blank")  // Joined Collection
    private String fromCollection;

    @JsonPropertyDescription("Join key in base collection (e.g., merchantNumber).")
    @NotBlank(message = "localField cannot be blank")  // Field from baseCollection
    private String localField;

    @JsonPropertyDescription("Join key in joined collection (e.g., merchantNumber).")
    @NotBlank(message = "foreignField cannot be blank")  // Field from fromCollection
    private String foreignField;

    @JsonPropertyDescription("Alias name for joined data in output (e.g., settlement).")
    @NotBlank(message = "alias cannot be blank")
    private String alias;

    @JsonPropertyDescription("Join type: LEFT (default) or INNER.")
    private JoinType joinType = JoinType.LEFT;

    @JsonPropertyDescription("Optional: date field in joined collection for filtering inside $lookup (e.g., settlementDate).")
    private String joinDateField;

    @JsonPropertyDescription("Date field type in joined collection (STRING, DATE, DATETIME, INSTANT).")
    private String joinDateFieldType;
}
