package com.railcab.reports.generation.reportformats;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.reportformats.xlsx.XLSXGenerator;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;

@Component
public class XlsxReportFormatWriterStrategy implements ReportFormatWriterStrategy {

    @Override
    public ReportFormatEnum format() {
        return ReportFormatEnum.XLSX;
    }

    @Override
    public void write(Iterator<Map<String, Object>> iterator,
                      OutputStream outputStream,
                      ReportSpec spec,
                      String aesKey,
                      String filename) {
        XLSXGenerator.writeXlsx(null, iterator, outputStream, spec, aesKey);
    }
}
