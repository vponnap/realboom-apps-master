package com.railcab.reports.setup.reportsconfig.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionRule {

    @JsonPropertyDescription("Primary transaction type for this rule")
    private EnumHelper.SummaryTxnType transactionType;

}

