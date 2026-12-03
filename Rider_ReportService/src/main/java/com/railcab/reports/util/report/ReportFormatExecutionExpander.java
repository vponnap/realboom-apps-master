package com.railcab.reports.util.report;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

public final class ReportFormatExecutionExpander {

    private static final ObjectMapper FALLBACK_MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());

    private ReportFormatExecutionExpander() {
    }

    public static List<ReportFormatEnum> resolveFormats(ReportSpec spec) {
        Set<ReportFormatEnum> formats = new LinkedHashSet<>();
        if (spec != null && spec.getReportFormats() != null) {
            spec.getReportFormats().stream()
                    .filter(format -> format != null)
                    .forEach(formats::add);
        }
        if (formats.isEmpty() && spec != null && spec.getReportFormat() != null) {
            formats.add(spec.getReportFormat());
        }
        return new ArrayList<>(formats);
    }

    public static boolean hasMultipleFormats(ReportSpec spec) {
        return resolveFormats(spec).size() > 1;
    }

    public static ReportSpec cloneForFormat(ObjectMapper mapper, ReportSpec source, ReportFormatEnum format) {
        ObjectMapper effectiveMapper = mapper != null ? mapper : FALLBACK_MAPPER;
        ReportSpec clone = effectiveMapper.convertValue(source, ReportSpec.class);
        clone.setReportFormat(format);
        clone.setReportFormats(List.of(format));
        return clone;
    }
}
