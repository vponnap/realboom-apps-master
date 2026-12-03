package com.railcab.reports.generation.reportformats;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.reportformats.csv.CsvWriterUtil;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;

@Component
public class CsvReportFormatWriterStrategy implements ReportFormatWriterStrategy {

    @Override
    public ReportFormatEnum format() {
        return ReportFormatEnum.CSV;
    }

    @Override
    public void write(Iterator<Map<String, Object>> iterator,
                      OutputStream outputStream,
                      ReportSpec spec,
                      String aesKey,
                      String filename) {
        CsvWriterUtil.writeCsv(iterator, outputStream, aesKey, spec, filename);
    }
}
