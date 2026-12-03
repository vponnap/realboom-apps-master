
package com.railcab.reports.generation.reportformats.xlsx;

import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;

import java.math.BigDecimal;
import java.util.*;

import com.railcab.reports.constants.EnumHelper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.file.FileWriterUtilHelper;

@Component
public class SummaryAggregator {

    public static class SummaryMatrix {
        final int networkCount;
        final int typeCount;
        final List<NetworkType> networks;
        final List<EnumHelper.SummaryTxnType> types;
        final SummaryHolder[][] data;

        SummaryMatrix(List<NetworkType> networks, List<EnumHelper.SummaryTxnType> types) {
            this.networks = networks;
            this.types = types;
            this.networkCount = networks.size();
            this.typeCount = types.size();
            this.data = new SummaryHolder[networkCount][typeCount];
            for (int i = 0; i < networkCount; i++) {
                for (int j = 0; j < typeCount; j++) {
                    data[i][j] = new SummaryHolder();
                }
            }
        }

        public int networkCount() {
            return networkCount;
        }

        public int typeCount() {
            return typeCount;
        }
    }

    public static class SummaryHolder {
        long count = ReportsConstants.ZERO_LONG;
        BigDecimal amount = ReportsConstants.BIGDECIMAL_ZERO;

        void add(BigDecimal amt) {
            count++;
            amount = amount.add(amt);
        }
    }

    public static SummaryMatrix aggregateSummaryMatrix(Iterator<Map<String, Object>> rows, ReportSpec spec) {
        List<NetworkType> networks = spec.getPaymentNetworks();
        List<EnumHelper.SummaryTxnType> types = spec.getSummaryTransactionTypes() != null && !spec.getSummaryTransactionTypes().isEmpty() ? spec.getSummaryTransactionTypes() : List.of(EnumHelper.SummaryTxnType.PURCHASE, EnumHelper.SummaryTxnType.REJECT, EnumHelper.SummaryTxnType.REFUND, EnumHelper.SummaryTxnType.REVERSAL, EnumHelper.SummaryTxnType.VOID, EnumHelper.SummaryTxnType.PREAUTH);
        SummaryMatrix matrix = new SummaryMatrix(networks, types);
        Map<NetworkType, Integer> networkIndex = new EnumMap<>(NetworkType.class);
        for (int i = 0; i < networks.size(); i++) {
            networkIndex.put(networks.get(i), i);
        }
        Map<EnumHelper.SummaryTxnType, Integer> typeIndex = new EnumMap<>(EnumHelper.SummaryTxnType.class);
        for (int i = 0; i < types.size(); i++) {
            typeIndex.put(types.get(i), i);
        }
        Set<EnumHelper.SummaryTxnType> allowedTypes = new HashSet<>(types);
        while (rows.hasNext()) {
            Map<String, Object> row = rows.next();
            TransactionType rawType = FileWriterUtilHelper.normalizeRawType(FileWriterUtilHelper.extractRawTxnType(row));
            TransactionStatus status = FileWriterUtilHelper.normalizeStatus(FileWriterUtilHelper.extractStatus(row));
            NetworkType network = FileWriterUtilHelper.normalizeNetwork(FileWriterUtilHelper.extractNetwork(row));
            if (rawType == null || status == null || network == null) continue;
            Integer ni = networkIndex.get(network);
            if (ni == null) continue;
            EnumHelper.SummaryTxnType summaryType = FileWriterUtilHelper.resolveSwitchTxnType(rawType, status, network);
            if (summaryType == null || !allowedTypes.contains(summaryType)) continue;
            Integer ti = typeIndex.get(summaryType);
            if (ti == null) continue;
            BigDecimal amt = FileWriterUtilHelper.toBD(FileWriterUtilHelper.extractAmount(row, spec));
            if (amt == null) amt = ReportsConstants.BIGDECIMAL_ZERO;
            matrix.data[ni][ti].add(amt);
        }
        return matrix;
    }

    public static List<String> buildSummaryHeader(ReportSpec spec) {
        List<String> headers = new ArrayList<>();
        headers.add(ReportsConstants.SERIAL_NO);
        headers.add(ReportsConstants.NETWORK);
        List<EnumHelper.SummaryTxnType> types = spec.getSummaryTransactionTypes() != null && !spec.getSummaryTransactionTypes().isEmpty() ? spec.getSummaryTransactionTypes() : List.of(EnumHelper.SummaryTxnType.PURCHASE, EnumHelper.SummaryTxnType.REJECT, EnumHelper.SummaryTxnType.REFUND, EnumHelper.SummaryTxnType.REVERSAL, EnumHelper.SummaryTxnType.VOID, EnumHelper.SummaryTxnType.PREAUTH);
        for (EnumHelper.SummaryTxnType t : types) {
            headers.add(t.name() + ReportsConstants.COUNT_HEADER);
            headers.add(t.name() + ReportsConstants.AMOUNT_HEADER);
        }
        return headers;
    }

    public static int writeSummaryMatrixRows(Sheet sheet, int rowIdx, ReportSpec spec, SummaryMatrix matrix, XlsxStyleBundle styles) {
        int serial = ReportsConstants.SERIAL_START;
        for (int i = 0; i < matrix.networkCount; i++) {
            Row row = sheet.createRow(rowIdx++);
            int c = ReportsConstants.ZERO_INT;
            row.createCell(c++).setCellValue(serial++);
            row.createCell(c++).setCellValue(matrix.networks.get(i).name());
            for (int j = 0; j < matrix.typeCount; j++) {
                SummaryHolder sh = matrix.data[i][j];
                row.createCell(c++).setCellValue(sh.count);
                Cell amtCell = row.createCell(c++);
                amtCell.setCellValue(sh.amount.doubleValue());
                amtCell.setCellStyle(styles.money());
            }
        }
        return rowIdx;
    }

    public static int writeSummaryTotalRow(Sheet sheet, int rowIdx, SummaryMatrix matrix, XlsxStyleBundle styles) {
        Row totalRow = sheet.createRow(rowIdx);
        int c = ReportsConstants.ZERO_INT;
        // Empty S.No
        Cell emptyCell = totalRow.createCell(c++);
        emptyCell.setCellValue(ReportsConstants.EMPTY_STRING);
        emptyCell.setCellStyle(styles.header());
        // "Total" label
        Cell totalLabel = totalRow.createCell(c++);
        totalLabel.setCellValue(ReportsConstants.TOTAL_HEADER);
        totalLabel.setCellStyle(styles.header());
        // Totals per SummaryTxnType
        for (int j = 0; j < matrix.typeCount; j++) {
            long totalCount = ReportsConstants.ZERO_LONG;
            BigDecimal totalAmount = ReportsConstants.BIGDECIMAL_ZERO;
            for (int i = 0; i < matrix.networkCount; i++) {
                SummaryHolder sh = matrix.data[i][j];
                totalCount += sh.count;
                totalAmount = totalAmount.add(sh.amount);
            }
            // Count
            Cell cntCell = totalRow.createCell(c++);
            cntCell.setCellValue(totalCount);
            cntCell.setCellStyle(styles.header());
            // Amount
            Cell amtCell = totalRow.createCell(c++);
            amtCell.setCellValue(totalAmount.doubleValue());
            amtCell.setCellStyle(styles.amountHeader());
        }
        return rowIdx;
    }
}
