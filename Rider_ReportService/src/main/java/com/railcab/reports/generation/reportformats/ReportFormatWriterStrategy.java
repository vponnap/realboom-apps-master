package com.railcab.reports.generation.reportformats;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;

/**
 * Strategy contract for writing report content for a specific format.
 */
public interface ReportFormatWriterStrategy {

    ReportFormatEnum format();

    void write(Iterator<Map<String, Object>> iterator,
               OutputStream outputStream,
               ReportSpec spec,
               String aesKey,
               String filename);
}
