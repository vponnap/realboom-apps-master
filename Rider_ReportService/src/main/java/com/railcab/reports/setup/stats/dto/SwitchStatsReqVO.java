package com.railcab.reports.setup.stats.dto;

import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.constants.EnumHelper.GraphEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class SwitchStatsReqVO {

    private GraphEnum graphName;
    private FrequencyEnum frequencyEnum;
    private ReportFormatEnum reportFormat;

    private String chartType;
}

