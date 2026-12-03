package com.railcab.reports.generation.reportformats.csv;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import com.railcab.reports.constants.EnumHelper;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.AcquiringType;
import com.railcab.reports.constants.EnumHelper.DeviceChannel;
import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.SettlementType;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.generation.summary.dto.SummaryDetail;
import com.railcab.reports.generation.summary.dto.SummaryHolder;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.file.FileWriterUtilHelper;
import com.railcab.reports.util.report.ReportRowFlattener;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class CsvWriterUtil {

    // Private constructor to prevent instantiation
    private CsvWriterUtil() {
    }

    public static void writeCsv(Iterator<Map<String, Object>> docs, OutputStream outputStream, String aesKey, ReportSpec spec, String filename) {
        Objects.requireNonNull(docs, ReportsConstants.ERR_DOCS_NULL);
        Objects.requireNonNull(outputStream, ReportsConstants.ERR_OUTPUT_STREAM_NULL);
        switch (spec.getReportType()) {
            case GENERAL -> writeCsvGeneralStreaming(docs, outputStream, aesKey, spec, filename);
            default ->
                    throw new IllegalArgumentException(ReportsConstants.ERR_UNKNOWN_REPORT_TYPE_PREFIX + spec.getReportType());
        }
    }

    public static void writeCsvGeneralStreaming(
            Iterator<Map<String, Object>> docs,
            OutputStream outputStream,
            String aesKey,
            ReportSpec spec,
            String filename) {

        Objects.requireNonNull(docs, ReportsConstants.ERR_DOCS_NULL);

        final String EOL = ReportsConstants.CSV_EOL_LF;
        final ZoneId ZONE = ZoneId.systemDefault();
        final LocalDate today = LocalDate.now(ZONE);
        final DateTimeFormatter DMY = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY);
        final ThreadLocal<DecimalFormat> MONEY_FMT =
                ThreadLocal.withInitial(() -> new DecimalFormat(ReportsConstants.MONEY_FORMAT));

        /* -------------------- HEADER RESOLUTION -------------------- */
        final List<String> dataKeys = new ArrayList<>();
        final List<String> displayHeaders = new ArrayList<>();

        Iterator<Map<String, Object>> finalDocs = docs;

        if (spec.getMultiCollectionHeaderColumns() != null && !spec.getMultiCollectionHeaderColumns().isEmpty()) {

            Map<String, Map<String, String>> multiHeaders = spec.getMultiCollectionHeaderColumns();
            Map<String, String> firstCollectionHeaders = multiHeaders.values().iterator().next();

            dataKeys.addAll(firstCollectionHeaders.keySet());
            displayHeaders.addAll(firstCollectionHeaders.values());

        } else if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {

            Map<String, String> headerMap = spec.getCustomizedHeaderColumns();

            for (Map.Entry<String, String> entry : headerMap.entrySet()) {
                String originalKey = entry.getKey();
                String headerName = entry.getValue();

                String resolvedKey = originalKey;

                if (Boolean.TRUE.equals(spec.getRelationalJoin()) && originalKey.contains(".")) {
                    resolvedKey = originalKey.replace(".", "_");
                }

                dataKeys.add(resolvedKey);
                displayHeaders.add(headerName);
            }

        } else if (spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty()) {

            dataKeys.addAll(spec.getHeaderColumns());
            displayHeaders.addAll(spec.getHeaderColumns());

        } else {
            if (docs.hasNext()) {

                Map<String, Object> firstRowRaw = docs.next();
                Map<String, Object> firstRow = ReportRowFlattener.flattenRow(firstRowRaw, "_");

                dataKeys.addAll(firstRow.keySet());
                displayHeaders.addAll(firstRow.keySet());

                log.warn("CSV headers missing â†’ auto-derived from data");

                final Iterator<Map<String, Object>> originalDocs = docs;

                finalDocs = new Iterator<>() {
                    private boolean firstReturned = false;

                    @Override
                    public boolean hasNext() {
                        return !firstReturned || originalDocs.hasNext();
                    }

                    @Override
                    public Map<String, Object> next() {
                        if (!firstReturned) {
                            firstReturned = true;
                            return firstRow;
                        }
                        return ReportRowFlattener.flattenRow(originalDocs.next(), "_");
                    }
                };

            } else {
                throw new IllegalArgumentException("No data available to derive CSV headers");
            }
        }

        // Add serial column
//        dataKeys.add(0, ReportsConstants.CSV_SERIAL_HEADER);
//        displayHeaders.add(0, ReportsConstants.CSV_SERIAL_HEADER);

        final String[] keys = dataKeys.toArray(new String[0]);
        final int columnCount = keys.length;
        final String[] record = new String[columnCount];

        long totalCount = 0L;
        BigDecimal totalTxnAmount = BigDecimal.ZERO;
        BigDecimal totalMdrAmount = BigDecimal.ZERO;
        BigDecimal totalNetAmount = BigDecimal.ZERO;
        BigDecimal totalGstAmount = BigDecimal.ZERO;
        BigDecimal totalNetPayableAmount = BigDecimal.ZERO;

        /* -------------------- CSV STREAMING -------------------- */
        try (BufferedOutputStream bos = new BufferedOutputStream(outputStream, 128 * 1024);
             OutputStreamWriter writer = new OutputStreamWriter(bos, StandardCharsets.UTF_8);
             CSVPrinter csv = new CSVPrinter(writer, CSVFormat.DEFAULT.withRecordSeparator(EOL))) {

            // META
            FileWriterUtilHelper.writeSummary(csv, spec, spec.getOutputFileName());

            // HEADER
            csv.printRecord(displayHeaders);

            final int CSV_BATCH_SIZE = 1000;
            final List<String[]> batch = new ArrayList<>(CSV_BATCH_SIZE);

            int rowCounter = 0;
            while (finalDocs.hasNext()) {

                Map<String, Object> row = finalDocs.next();

//                record[0] = String.valueOf(++serial);
                totalCount++;

                for (int i = 0; i < columnCount; i++) {
                    Object value = row.get(keys[i]);
                    record[i] = FileWriterUtilHelper.stringify(value, DMY, MONEY_FMT.get());
                }

                // Amount aggregation
                if (spec.getAmountFieldName() != null) {
                    totalTxnAmount = totalTxnAmount.add(
                            FileWriterUtilHelper.safeToBigDecimal(row.get(spec.getAmountFieldName())));
                }
                if (spec.getMdrAmountFieldName() != null) {
                    totalMdrAmount = totalMdrAmount.add(
                            FileWriterUtilHelper.safeToBigDecimal(row.get(spec.getMdrAmountFieldName())));
                }
                if (spec.getNetAmountFieldName() != null) {
                    totalNetAmount = totalNetAmount.add(
                            FileWriterUtilHelper.safeToBigDecimal(row.get(spec.getNetAmountFieldName())));
                }
                if (spec.getGstAmountFieldName() != null) {
                    totalGstAmount = totalGstAmount.add(
                            FileWriterUtilHelper.safeToBigDecimal(row.get(spec.getGstAmountFieldName())));
                }
                if (spec.getNetPayableAmountFieldName() != null) {
                    totalNetPayableAmount = totalNetPayableAmount.add(
                            FileWriterUtilHelper.safeToBigDecimal(row.get(spec.getNetPayableAmountFieldName())));
                }

                batch.add(record.clone());

                if (batch.size() == CSV_BATCH_SIZE) {
                    csv.printRecords(batch);
                    batch.clear();
                }

                if ((++rowCounter & 0x1FFFF) == 0){
                    csv.flush();
                }
            }

            if (!batch.isEmpty()) {
                csv.printRecords(batch);
            }

            csv.flush();
            csv.println();

            FileWriterUtilHelper.writeSummaryFooter(
                    csv,
                    spec,
                    totalCount,
                    totalTxnAmount,
                    totalMdrAmount,
                    totalNetAmount,
                    totalGstAmount,
                    totalNetPayableAmount
            );

        } catch (IOException e) {
            throw new RuntimeException("CSV generation failed", e);
        }
    }
}
