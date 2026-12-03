package com.railcab.reports.dto.search;

import javax.validation.constraints.NotNull;

import com.railcab.reports.constants.EnumHelper.Operator;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FieldSearchCriteria {
    private String field;
    @NotNull
    private Operator operator;
    private String value;
}


