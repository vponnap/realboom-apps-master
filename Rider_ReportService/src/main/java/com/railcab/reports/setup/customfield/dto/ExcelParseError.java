package com.railcab.reports.setup.customfield.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ExcelParseError {

    private String collection;
    private String field; // nullable
    private String reason;

}
