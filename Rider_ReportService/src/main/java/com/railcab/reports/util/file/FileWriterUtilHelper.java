package com.railcab.reports.util.file;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.DecimalFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.*;

import com.railcab.reports.constants.EnumHelper;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Component;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormat;

import java.io.IOException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class FileWriterUtilHelper {

//	private static final String F_NETWORK = "d0139";
//	private static final String F_DEVICE_CHANNEL = "d0140";
//	private static final String F_ACQUIRING_TYPE = "d0181";
//	private static final String F_SETTLEMENT_TYPE = "d0222";

    /**
     * Writes a value into a specific cell with the relevant formatting logic:
     * <ul>
     * <li>If value is {@code null}, writes an empty string</li>
     * <li>If {@code isMoney=true} and value is numeric → applies money style</li>
     * <li>If value is a {@link LocalDate} → applies date style</li>
     * <li>If value is a {@link LocalDateTime} → applies date-time style</li>
     * <li>Else, writes value as string using body style</li>
     * </ul>
     *
     * @param row     The sheet row
     * @param col     Column index
     * @param val     Value to write
     * @param styles  Style bundle for formatting
     * @param isMoney Whether value should be treated as monetary
     */
    public static void writeCell(Row row, int col, Object val, XlsxStyleBundle styles, boolean isMoney) {

		Cell cell = row.createCell(col);
		if (val == null) {
			cell.setCellValue(ReportsConstants.EMPTY_STRING);
			cell.setCellStyle(styles.body());
			return;
		}
		if (val instanceof Number && isMoney) {
			cell.setCellValue(((Number) val).doubleValue());
			cell.setCellStyle(styles.money());
			return;
		}
		if (val instanceof LocalDate) {
			cell.setCellValue((LocalDate) val);
			cell.setCellStyle(styles.date());
			return;
		}
		if (val instanceof LocalDateTime) {
			cell.setCellValue((LocalDateTime) val);
			cell.setCellStyle(styles.dateTime());
			return;
		}
		String stringValue = String.valueOf(val);

		if (!isMoney && stringValue.matches("\\d{12,}")) {
			CellStyle textStyle = row.getSheet().getWorkbook().createCellStyle();
			DataFormat format = row.getSheet().getWorkbook().createDataFormat();
			textStyle.setDataFormat(format.getFormat("@"));

			cell.setCellValue(stringValue);
			cell.setCellStyle(textStyle);
			return;
		}
		if (val instanceof Number) {
			cell.setCellValue(((Number) val).doubleValue());
			cell.setCellStyle(styles.body());
			return;
		}
		cell.setCellValue(stringValue);
		cell.setCellStyle(styles.body());
	}
    /**
     * Masks PAN numbers and UPI IDs for privacy and compliance.
     */
    static String maskedPan(String input) {
        if (input == null || input.isEmpty()) return ReportsConstants.EMPTY_STRING;
        if (input.matches(ReportsConstants.REGEX_PAN)) {
            return input.replaceAll(ReportsConstants.REGEX_PAN_REPLACE, ReportsConstants.PAN_MASK_PATTERN);
        } else if (input.contains(ReportsConstants.AT_SYMBOL)) {
            String[] parts = input.split(ReportsConstants.AT_SYMBOL);
            if (parts.length == ReportsConstants.TWO_INT) {
                String userPart = parts[ReportsConstants.ZERO_INT];
                String domainPart = parts[ReportsConstants.ONE_INT];
                String prefix = userPart.length() >= ReportsConstants.TWO_INT ? userPart.substring(ReportsConstants.ZERO_INT, ReportsConstants.TWO_INT) : userPart;
                return prefix + ReportsConstants.MASK_STARS + ReportsConstants.AT_SYMBOL + domainPart;
            } else {
                return input; // Malformed UPI, return as-is
            }
        }
        return input;
    }

    /**
     * Automatically resizes all columns in the sheet when auto-fit is enabled.
     */
    public static void autoFit(Sheet sheet, int totalColumns, TemplateConfig cfg) {
        if (!Boolean.TRUE.equals(cfg.isAutoFitColumns())) {
            return;
        }
        for (int i = ReportsConstants.ZERO_INT; i < totalColumns; i++) {
            try {
                sheet.autoSizeColumn(i);
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Resolves display headers for XLSX generation.
     */
    public static List<String> resolveHeaders(ReportSpec spec) {
        List<String> headers = new ArrayList<>();
        log.info(ReportsConstants.LOG_RESOLVE_HEADERS_START);
        if (spec == null) {
            log.warn(ReportsConstants.LOG_REPORT_SPEC_NULL_HEADERS);
            return headers;
        }
        log.info(ReportsConstants.LOG_CUSTOM_HEADERS_PRESENT, spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty());
        log.info(ReportsConstants.LOG_DEFAULT_HEADERS_PRESENT, spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty());
        if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {
            log.info(ReportsConstants.LOG_USING_CUSTOM_HEADERS);
            spec.getCustomizedHeaderColumns().forEach((key, value) -> {
                log.info(ReportsConstants.LOG_HEADER_KEY_VALUE, key, value);
                headers.add(value);
            });
            log.info(ReportsConstants.LOG_FINAL_HEADERS_CUSTOM, headers);
            return headers;
        }
        if (spec.getHeaderColumns() != null) {
            log.info(ReportsConstants.LOG_USING_DEFAULT_HEADERS);
            spec.getHeaderColumns().forEach(h -> log.info(ReportsConstants.LOG_HEADER_VALUE, h));
            headers.addAll(spec.getHeaderColumns());
        }
        log.info(ReportsConstants.LOG_FINAL_HEADERS_DEFAULT, headers);
        log.info(ReportsConstants.LOG_RESOLVE_HEADERS_END);
        return headers;
    }

    /**
     * Resolves JSON/DB keys for each column.
     */
    public static List<String> resolveDataKeys(ReportSpec spec) {
        log.info(ReportsConstants.LOG_RESOLVE_DATA_KEYS_START);
        List<String> keys = new ArrayList<>();
        if (spec == null) {
            log.warn(ReportsConstants.LOG_REPORT_SPEC_NULL_KEYS);
            return keys;
        }
        boolean hasCustom = spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty();
        boolean hasDefault = spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty();
        log.info(ReportsConstants.LOG_CUSTOM_HEADERS_PRESENT, hasCustom);
        log.info(ReportsConstants.LOG_DEFAULT_HEADERS_PRESENT, hasDefault);
        if (hasCustom) {
            log.info(ReportsConstants.LOG_USING_CUSTOM_KEYS);
            spec.getCustomizedHeaderColumns().keySet().forEach(key -> {
                log.info(ReportsConstants.LOG_KEY_ADDED, key);
                keys.add(key);
            });
            log.info(ReportsConstants.LOG_FINAL_KEYS_CUSTOM, keys);
            log.info(ReportsConstants.LOG_RESOLVE_DATA_KEYS_END);
            return keys;
        }
        if (hasDefault) {
            log.info(ReportsConstants.LOG_USING_DEFAULT_KEYS);
            spec.getHeaderColumns().forEach(col -> {
                log.info(ReportsConstants.LOG_KEY_ADDED, col);
                keys.add(col);
            });
        }
        log.info(ReportsConstants.LOG_FINAL_KEYS_DEFAULT, keys);
        log.info(ReportsConstants.LOG_RESOLVE_DATA_KEYS_END);
        return keys;
    }

    /**
     * Returns a fixed list of column headers used in the Detailed Summary XLSX.
     */
    public static List<String> buildHeaders() {
        return Arrays.asList(ReportsConstants.DETAILED_SUMMARY_HEADERS);
    }

    /**
     * Safely converts any object to BigDecimal.
     */
    public static BigDecimal toBD(Object v) {
        if (v == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(v.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Case-insensitive comparison.
     */
    public static boolean equalsIgnoreCase(Object a, String b) {
        return a != null && b != null && a.toString().equalsIgnoreCase(b);
    }

    /**
     * Converts an object to string; null → empty.
     */
    public static String asStr(Object o) {
        return o == null ? ReportsConstants.EMPTY_STRING : o.toString();
    }

    /**
     * Maps a configured font family name to an iText {@link Font.FontFamily}.
     * Unsupported or null names gracefully fall back to HELVETICA.
     *
     * @param fontFamilyName the configured font name (e.g., "HELVETICA", "COURIER")
     * @return resolved {@link Font.FontFamily}, never null
     */
    public static Font.FontFamily mapFontFamily(String fontFamilyName) {
        if (fontFamilyName == null) return Font.FontFamily.HELVETICA;
        switch (fontFamilyName.toUpperCase()) {
            case ReportsConstants.FONT_NAME_COURIER:
                return Font.FontFamily.COURIER;
            case ReportsConstants.FONT_NAME_HELVETICA:
                return Font.FontFamily.HELVETICA;
            case ReportsConstants.FONT_NAME_TIMES_ROMAN:
                return Font.FontFamily.TIMES_ROMAN;
            case ReportsConstants.FONT_NAME_SYMBOL:
                return Font.FontFamily.SYMBOL;
            case ReportsConstants.FONT_NAME_ZAPFDINGBATS:
                return Font.FontFamily.ZAPFDINGBATS;
            default:
                return Font.FontFamily.HELVETICA;
        }
    }

    /**
     * Applies border styling for a table cell based on the configured style name.
     * <p>
     * Supported styles:
     * <ul>
     * <li>NONE</li>
     * <li>SOLID</li>
     * <li>DOTTED</li>
     * <li>DASHED</li>
     * <li>DOUBLE</li>
     * <li>GROOVE</li>
     * <li>RIDGE</li>
     * <li>INSET</li>
     * <li>OUTSET</li>
     * </ul>
     * Unsupported styles revert to SOLID.
     *
     * @param cell        target PDF cell
     * @param borderStyle configured border style string
     * @param borderColor border color to apply
     */

    public void applyBorderStyle(PdfPCell cell, String borderStyle, BaseColor borderColor) {
        switch (borderStyle.toUpperCase()) {
            case ReportsConstants.BORDER_STYLE_NONE:
                cell.setBorder(Rectangle.NO_BORDER);
                break;
            case ReportsConstants.BORDER_STYLE_SOLID:
                cell.setBorder(Rectangle.BOX);
                break;
            case ReportsConstants.BORDER_STYLE_DOTTED:
            case ReportsConstants.BORDER_STYLE_DASHED:
            case ReportsConstants.BORDER_STYLE_DOUBLE:
            case ReportsConstants.BORDER_STYLE_GROOVE:
            case ReportsConstants.BORDER_STYLE_RIDGE:
            case ReportsConstants.BORDER_STYLE_INSET:
            case ReportsConstants.BORDER_STYLE_OUTSET:
                cell.setBorder(Rectangle.BOX);
                break;
            default:
                cell.setBorder(Rectangle.BOX);
        }
        cell.setBorderColor(borderColor);
    }

    /**
     * Maps a page size string (A4, LETTER, LEGAL, A0–B5, TABLOID, LEDGER) to an
     * iText {@link Rectangle} page size.
     *
     * @param size page size name, case-insensitive
     * @return mapped iText page size, defaults to A4
     */

    public static Rectangle mapPageSize(String size) {
        switch (size.toUpperCase()) {
            case ReportsConstants.PAGE_SIZE_LETTER:
                return PageSize.LETTER;
            case ReportsConstants.PAGE_SIZE_LEGAL:
                return PageSize.LEGAL;
            case ReportsConstants.PAGE_SIZE_A0:
                return PageSize.A0;
            case ReportsConstants.PAGE_SIZE_A1:
                return PageSize.A1;
            case ReportsConstants.PAGE_SIZE_A2:
                return PageSize.A2;
            case ReportsConstants.PAGE_SIZE_A3:
                return PageSize.A3;
            case ReportsConstants.PAGE_SIZE_A4:
                return PageSize.A4;
            case ReportsConstants.PAGE_SIZE_A5:
                return PageSize.A5;
            case ReportsConstants.PAGE_SIZE_A6:
                return PageSize.A6;
            case ReportsConstants.PAGE_SIZE_B0:
                return PageSize.B0;
            case ReportsConstants.PAGE_SIZE_B1:
                return PageSize.B1;
            case ReportsConstants.PAGE_SIZE_B2:
                return PageSize.B2;
            case ReportsConstants.PAGE_SIZE_B3:
                return PageSize.B3;
            case ReportsConstants.PAGE_SIZE_B4:
                return PageSize.B4;
            case ReportsConstants.PAGE_SIZE_B5:
                return PageSize.B5;
            case ReportsConstants.PAGE_SIZE_TABLOID:
                return PageSize.TABLOID;
            case ReportsConstants.PAGE_SIZE_LEDGER:
                return PageSize.LEDGER;
            default:
                return PageSize.A4;
        }
    }

    /**
     * Loads logo bytes from file path provided in {@link ReportsMetadata}.
     * <p>
     * If the file does not exist or cannot be read, an empty byte array is
     * returned.
     *
     * @param reportsMetadata metadata containing filePath reference
     * @return the logo bytes, or empty array if unavailable
     * @throws IOException if file access fails unexpectedly
     */
    public byte[] getLogoBytes(FileUploadMetadata reportsMetadata) throws IOException {
        log.info(ReportsConstants.LOG_LOGO_PATH, reportsMetadata.getFilePath());
        if (reportsMetadata == null || reportsMetadata.getFilePath() == null) {
            return new byte[0];
        }


        Path path = Paths.get(reportsMetadata.getFilePath());
        if (Files.exists(path)) {
            try {
                return Files.readAllBytes(path);
            } catch (java.io.IOException e) {
                e.printStackTrace();
            }
        }
        return new byte[0];
    }

    /**
     * Converts a hex color string (e.g., "#FF00AA") into an iText
     * {@link BaseColor}.
     * <p>
     * Invalid or null hex strings default to black.
     *
     * @param hex hex color string
     * @return resolved {@link BaseColor}
     */
    public static BaseColor hexToItextColor(String hex) {
        if (hex == null || !hex.matches(ReportsConstants.REGEX_HEX_COLOR)) {
            return BaseColor.BLACK;
        }
        log.info(ReportsConstants.LOG_HEX_CODE, hex);
        String colorString = hex.substring(1);
        int r = Integer.parseInt(colorString.substring(0, 2), 16);
        int g = Integer.parseInt(colorString.substring(2, 4), 16);
        int b = Integer.parseInt(colorString.substring(4, 6), 16);
        log.info(ReportsConstants.LOG_RGB_CODE, r, g, b);
        return new BaseColor(r, g, b);
    }

    /**
     * Adds a summary key-value row into a two-column PDF table.
     *
     * @param table   the target PDF table
     * @param key     left-hand cell label
     * @param val     right-hand cell value
     * @param keyFont font for label cell
     * @param valFont font for value cell
     */
    public static void addSummaryRow(PdfPTable table, String key, String val, Font keyFont, Font valFont) {
        PdfPCell k = new PdfPCell(new Phrase(key, keyFont));
        k.setHorizontalAlignment(Element.ALIGN_LEFT);
        k.setBackgroundColor(new BaseColor(245, 245, 245));
        table.addCell(k);
        PdfPCell v = new PdfPCell(new Phrase(val != null ? val : ReportsConstants.EMPTY_STRING, valFont));
        v.setHorizontalAlignment(Element.ALIGN_LEFT);
        table.addCell(v);
    }

    /**
     * Safely returns a non-null string.
     *
     * @param s input string
     * @return s or empty string if null
     */
    public static String nonNull(String s) {
        return s == null ? ReportsConstants.EMPTY_STRING : s;
    }

    /**
     * Converts common object types into a displayable string. Supports:
     * <ul>
     * <li>BigDecimal</li>
     * <li>Number</li>
     * <li>LocalDate</li>
     * <li>LocalDateTime</li>
     * <li>Date</li>
     * </ul>
     *
     * @param v value to stringify
     * @return formatted string, never null
     */
    public static String stringify(Object v) {
        if (v == null) return "";
        if (v instanceof CharSequence) return v.toString();
        if (v instanceof BigDecimal) return ((BigDecimal) v).toPlainString();
        if (v instanceof Number) return String.valueOf(v);
        if (v instanceof java.time.LocalDate) {
            return ((java.time.LocalDate) v)
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        }
        if (v instanceof java.time.LocalDateTime) {
            java.time.LocalDateTime ldt = (java.time.LocalDateTime) v;
            if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                return ldt.toLocalDate()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            }
            return ldt.format(java.time.format.DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
        }
        if (v instanceof java.util.Date) {
            java.time.LocalDateTime ldt = ((java.util.Date) v)
                    .toInstant()
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                return ldt.toLocalDate()
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));
            }
            return ldt.format(java.time.format.DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
        }
        return v.toString();
    }
    /**
     * Converts any numeric-like object into {@link BigDecimal}.
     * <p>
     * Handles:
     * <ul>
     * <li>BigDecimal</li>
     * <li>Number subclasses</li>
     * <li>String containing comma-separated numbers</li>
     * </ul>
     * Invalid values return BigDecimal.ZERO.
     *
     * @param v input value
     * @return parsed BigDecimal
     */
    public static BigDecimal toBigDecimal(Object v) {
        if (v == null) return BigDecimal.ZERO;
        if (v instanceof BigDecimal) return (BigDecimal) v;
        if (v instanceof Number) return new BigDecimal(v.toString());
        try {
            String s = v.toString().trim().replace(ReportsConstants.COMMA, ReportsConstants.EMPTY_STRING);
            if (s.isEmpty()) return BigDecimal.ZERO;
            return new BigDecimal(s);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Computes the total transaction amount for:
     * <ul>
     * <li>A specific network (VISA/MC/RUPAY)</li>
     * <li>A list of transaction types</li>
     * <li>An optional list of statuses</li>
     * </ul>
     *
     * @param entries  list of transaction maps
     * @param network  target network filter
     * @param txnTypes applicable transaction types
     * @param status   applicable statuses (optional)
     * @return sum of amounts as BigDecimal
     */
    public static BigDecimal getAmount(List<Map<String, Object>> entries, NetworkType network, List<TransactionType> txnTypes, List<TransactionStatus> status) {
        if (entries == null || entries.isEmpty()) return BigDecimal.ZERO;
        BigDecimal sum = BigDecimal.ZERO;
        log.info(ReportsConstants.LOG_ENTRIES, entries);
        log.info(ReportsConstants.LOG_TXN_TYPES, txnTypes);
        log.info(ReportsConstants.LOG_STATUS, status);
        for (Map<String, Object> m : entries) {
            String scheme = asStr(m.get(ReportsConstants.FIELD_D0139));
            String type = asStr(m.get(ReportsConstants.FIELD_D0136));
            String st = asStr(m.get(ReportsConstants.FIELD_D0134));
            if (!equalsIgnoreCase(scheme, network.name())) continue;
            if (txnTypes != null && !containsIgnoreCase(txnTypes, type)) continue;
            if (status != null && !containsIgnoreCase(status, st)) continue;
            sum = sum.add(toBigDecimal(m.get(ReportsConstants.FIELD_D004)));
        }
        return sum;
    }

    /**
     * Counts the number of entries matching network, transaction type(s), and
     * optional status filters.
     *
     * @param entries  list of row entries
     * @param network  target network
     * @param txnTypes allowed transaction types
     * @param status   allowed statuses (optional)
     * @return count of matching rows
     */
    public static long getCount(List<Map<String, Object>> entries, NetworkType network, List<TransactionType> txnTypes, List<TransactionStatus> status) {
        return entries.stream().filter(m -> equalsIgnoreCase(asStr(m.get(ReportsConstants.FIELD_D0139)), network.name())).filter(m -> txnTypes == null || containsIgnoreCase(txnTypes, asStr(m.get(ReportsConstants.FIELD_D0136)))).filter(m -> status == null || containsIgnoreCase(status, asStr(m.get(ReportsConstants.FIELD_D0134)))).count();
    }

    /**
     * Safe equalsIgnoreCase wrapper for null handling.
     *
     * @param a first string
     * @param b second string
     * @return true if both match ignoring case
     */
    public static boolean equalsIgnoreCase(String a, String b) {
        return StringUtils.equalsIgnoreCase(a, b);
    }

    /**
     * Checks whether the given Enum list contains a name matching `val`
     * (case-insensitive).
     *
     * @param list list of Enum values
     * @param val  string to match
     * @return true if match found
     */
    public static boolean containsIgnoreCase(List<? extends Enum<?>> list, String val) {
        if (list == null) return false;
        for (Enum<?> e : list)
            if (equalsIgnoreCase(e.name(), val)) return true;
        return false;
    }

    /**
     * Adds a formatted and optionally striped table cell.
     *
     * @param table   parent PDF table
     * @param text    cell text
     * @param font    font to apply
     * @param align   horizontal alignment
     * @param bgColor background color (striping)
     */
    public static void addCell(PdfPTable table, String text, Font font, int align, BaseColor bgColor) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : ReportsConstants.EMPTY_STRING, font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBackgroundColor(bgColor != null ? bgColor : BaseColor.WHITE);
        cell.setPadding(5f);
        table.addCell(cell);
    }

    /**
     * Converts internal TransactionType enum to human-readable label (e.g.,
     * PREAUTHCOMPLETION → "PREAUTH COMPLETION").
     *
     * @param txnType enum value
     * @return readable label or null
     */
    public static String getTxnType(TransactionType txnType) {
        if (txnType == null) return null;
        switch (txnType.name().toUpperCase()) {
            case ReportsConstants.TXN_TYPE_AUTH:
                return ReportsConstants.TXN_LABEL_PURCHASE;
            case ReportsConstants.TXN_TYPE_INCREMENTAL_PREAUTH:
                return ReportsConstants.TXN_LABEL_INCREMENTAL_PREAUTH;
            case ReportsConstants.TXN_TYPE_PREAUTH_COMPLETION:
                return ReportsConstants.TXN_LABEL_PREAUTH_COMPLETION;
            case ReportsConstants.TXN_TYPE_REFUND:
                return ReportsConstants.TXN_LABEL_REFUND;
            case ReportsConstants.TXN_TYPE_REVERSAL:
                return ReportsConstants.TXN_LABEL_REVERSAL;
            case ReportsConstants.TXN_TYPE_REVERSAL_TIMED_OUT:
                return ReportsConstants.TXN_LABEL_REVERSAL_TIMEDOUT;
            case ReportsConstants.TXN_TYPE_PREAUTH:
                return ReportsConstants.TXN_LABEL_PREAUTH;
            case ReportsConstants.TXN_TYPE_PREAUTH_CANCELLATION:
                return ReportsConstants.TXN_LABEL_PREAUTH_CANCELLATION;
            default:
                return null;
        }
    }

    /**
     * Returns the list of allowed transaction statuses for a given humanized
     * transaction type label.
     *
     * @param txnType readable txn type label
     * @return list of allowed statuses, or null if unsupported
     */
    public static List<TransactionStatus> getStatusForTxnType(String txnType) {
        if (txnType == null) return null;
        switch (txnType.toUpperCase()) {
            case ReportsConstants.TXN_LABEL_PURCHASE:
                return List.of(TransactionStatus.APPROVED);
            case ReportsConstants.TXN_LABEL_REFUND:
                return List.of(TransactionStatus.REFUNDED);
            case ReportsConstants.TXN_LABEL_REVERSAL:
            case ReportsConstants.TXN_LABEL_REVERSAL_TIMEDOUT:
                return List.of(TransactionStatus.REVERSED);
            case ReportsConstants.TXN_LABEL_PREAUTH:
            case ReportsConstants.TXN_LABEL_PREAUTH_COMPLETION:
            case ReportsConstants.TXN_LABEL_INCREMENTAL_PREAUTH:
                return List.of(TransactionStatus.APPROVED);
            default:
                return null;
        }
    }

    /**
     * Converts ENUM_NAME_STYLE strings to "Enum name style".
     *
     * @param text the raw input
     * @return human-readable label
     */
    public static String humanize(String text) {
        if (text == null || text.isBlank()) return ReportsConstants.EMPTY_STRING;
        text = text.replace(ReportsConstants.UNDERSCORE, ReportsConstants.SPACE).toLowerCase();
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    public static <E extends Enum<E>> E safeEnum(Class<E> enumClass, Object value) {
        if (value == null) return null;
        try {
            return Enum.valueOf(enumClass, String.valueOf(value).trim().toUpperCase());
        } catch (Exception e) {
            return null;
        }
    }

    public static void addCell(PdfPTable table, String value, Font font, boolean striped, BaseColor border, BaseColor rowStripColor) {
        PdfPCell cell = new PdfPCell(new Phrase(value, font));
        cell.setHorizontalAlignment(Element.ALIGN_LEFT);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderColor(border);
        cell.setPadding(5f);
        cell.setBackgroundColor(striped ? rowStripColor : BaseColor.WHITE);
        table.addCell(cell);
    }

    public static void addCellRight(PdfPTable table, String value, Font font, boolean striped, BaseColor border, BaseColor rowStripColor) {
        PdfPCell cell = new PdfPCell(new Phrase(value, font));
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBorderColor(border);
        cell.setPadding(5f);
        cell.setBackgroundColor(striped ? rowStripColor : BaseColor.WHITE);
        table.addCell(cell);
    }


    public static String stringify(Object v, DateTimeFormatter dmy, DecimalFormat moneyFmt) {
        if (v == null) return ReportsConstants.EMPTY_STRING;
        if (v instanceof CharSequence) {
            String s = v.toString();
            if (s.contains("T")) {
                int index = s.indexOf("T");
                if (index == 10) {
                    return s.substring(0, 10);
                }
            }
            return s;
        }
        if (v instanceof BigDecimal) {
            return ((BigDecimal) v).toPlainString();
        }

        if (v instanceof Number) {
            return String.valueOf(v);
        }
        if (v instanceof LocalDate) {
            return ((LocalDate) v).format(dmy);
        }
        if (v instanceof LocalDateTime) {
            LocalDateTime ldt = (LocalDateTime) v;
            if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                return ldt.toLocalDate().format(dmy);
            }
            return ldt.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
        }
        if (v instanceof java.time.Instant) {
            LocalDateTime ldt = ((java.time.Instant) v)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                return ldt.toLocalDate().format(dmy);
            }
            return ldt.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
        }
        if (v instanceof java.util.Date) {
            LocalDateTime ldt = ((java.util.Date) v)
                    .toInstant()
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime();
            if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                return ldt.toLocalDate().format(dmy);
            }
            return ldt.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
        }
        return v.toString();
    }
    public static <T extends Enum<T>> int indexOf(T[] arr, T value) {
        for (int i = 0; i < arr.length; i++)
            if (arr[i] == value) return i;
        return -1;
    }

    public static void writeSummaryFooter(CSVPrinter csv, ReportSpec spec, long totalCount, BigDecimal totalTxnAmount, BigDecimal totalMdrAmount, BigDecimal totalNetAmount, BigDecimal totalGstAmount, BigDecimal totalNetPayableAmount) throws IOException {
        if (spec.getReportType() == EnumHelper.ReportTypeEnum.GENERAL) {
            csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_COUNT, String.valueOf(totalCount));
            if (spec.getAmountFieldName() != null) {
                csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_AMOUNT, safePlain(totalTxnAmount));
            }
            if (spec.getMdrAmountFieldName() != null) {
                csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_MDR_AMOUNT, safePlain(totalMdrAmount));
            }
            if (spec.getGstAmountFieldName() != null) {
                csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_GST_AMOUNT, safePlain(totalGstAmount));
            }
            if (spec.getNetAmountFieldName() != null) {
                csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_NET_AMOUNT, safePlain(totalNetAmount));
            }
            if (spec.getNetPayableAmountFieldName() != null) {
                csv.printRecord(ReportsConstants.REPORT_LABEL_TOTAL_NET_PAYABLE_AMOUNT, safePlain(totalNetPayableAmount));
            }
        }
        csv.println(); // end trailer
    }

    private static String safePlain(BigDecimal value) {
        return value != null ? value.toPlainString() : BigDecimal.ZERO.toPlainString();
    }

    public static void writeSummary(CSVPrinter csv, ReportSpec spec, String filename) throws java.io.IOException {
        LocalDate today = LocalDate.now();
        DateTimeFormatter df = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY);
        csv.printRecord(ReportsConstants.REPORT_LABEL_NAME, filename);
        csv.printRecord(ReportsConstants.REPORT_LABEL_FREQUENCY, spec.getReportFrequency() != null ? spec.getReportFrequency().name() : "");
        csv.printRecord(ReportsConstants.REPORT_LABEL_CREATION_DATE, today.format(df));
        // --------DAILY --------
        if (spec.hasExecutionDateRange()) {
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_FORDATE, spec.getExecutionFromDate().toString());
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_TODATE, spec.getExecutionToDate().toString());
        } else if (EnumHelper.ReportFrequencyEnum.DAILY.equals(spec.getReportFrequency())) {
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_DATE, today.minusDays(1).format(df));
        }
        // -------- WEEKLY --------
        else if (EnumHelper.ReportFrequencyEnum.WEEKLY.equals(spec.getReportFrequency())) {
            LocalDate prevWeek = today.minusWeeks(1);
            LocalDate from = prevWeek.with(DayOfWeek.MONDAY);
            LocalDate to = prevWeek.with(DayOfWeek.SUNDAY);
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_WEEK, from.format(df) + " - " + to.format(df));
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_FORDATE, from.toString());
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_TODATE, to.toString());
        }
        // -------- MONTHLY --------
        else if (EnumHelper.ReportFrequencyEnum.MONTHLY.equals(spec.getReportFrequency())) {
            YearMonth prevMonth = YearMonth.now().minusMonths(1);
            String label = prevMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + prevMonth.getYear();
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_MONTH, label);
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_FORDATE, prevMonth.atDay(1).toString());
            csv.printRecord(ReportsConstants.REPORT_LABEL_FOR_TODATE, prevMonth.atEndOfMonth().toString());
        }
        csv.println();
    }

    public static boolean isApprovedForSummary(TransactionStatus status, TransactionType txn) {
        if (status == TransactionStatus.APPROVED) {
            return txn == TransactionType.AUTH || txn == TransactionType.PREAUTH || txn == TransactionType.PREAUTHCOMPLETION || txn == TransactionType.INCREMENTAL_PREAUTH;
        }
        if (status == TransactionStatus.REVERSED) {
            return txn == TransactionType.REVERSAL || txn == TransactionType.REVERSAL_TIMED_OUT || txn == TransactionType.PREAUTHCANCELLATION;
        }
        if (status == TransactionStatus.REFUNDED || status == TransactionStatus.INITIATED) {
            return txn == TransactionType.REFUND;
        }
        return false;
    }

    public static EnumHelper.SummaryTxnType resolveSwitchTxnType(TransactionType rawType, TransactionStatus status, NetworkType network) {
        if (network == NetworkType.UPI_NPCI && status == TransactionStatus.INITIATED) {
            return null;
        }
        if ((rawType == TransactionType.AUTH && status == TransactionStatus.APPROVED) || (rawType == TransactionType.INCREMENTAL_PREAUTH && status == TransactionStatus.APPROVED) || (rawType == TransactionType.PREAUTHCOMPLETION && status == TransactionStatus.APPROVED) || (rawType == TransactionType.REVERSAL_TIMED_OUT && status == TransactionStatus.DECLINED))
            return EnumHelper.SummaryTxnType.PURCHASE;
        if (rawType == TransactionType.REFUND && (status == TransactionStatus.REFUNDED || status == TransactionStatus.INITIATED))
            return EnumHelper.SummaryTxnType.REFUND;
        if ((rawType == TransactionType.REVERSAL || rawType == TransactionType.REVERSAL_TIMED_OUT) && status == TransactionStatus.REVERSED)
            return EnumHelper.SummaryTxnType.REVERSAL;
        if (rawType == TransactionType.VOID && status == TransactionStatus.VOIDED)
            return EnumHelper.SummaryTxnType.VOID;
        if ((rawType == TransactionType.PREAUTH || rawType == TransactionType.PREAUTHCANCELLATION) && (status == TransactionStatus.APPROVED || status == TransactionStatus.EXPIRED)) {
            return EnumHelper.SummaryTxnType.PREAUTH;
        }
        if (status == TransactionStatus.DECLINED || status == TransactionStatus.REQUEST)
            return EnumHelper.SummaryTxnType.REJECT;
        return null;
    }

    public static Object extractRawTxnType(Map<String, Object> row) {
        return firstNonNull(row.get(ReportsConstants.FIELD_TXN_TYPE));
    }

    public static Object extractStatus(Map<String, Object> row) {
        return firstNonNull(row.get(ReportsConstants.FIELD_TXN_STATUS));
    }

    public static Object extractNetwork(Map<String, Object> row) {
        return firstNonNull(row.get(ReportsConstants.FIELD_NETWORK));
    }

    public static Object extractAmount(Map<String, Object> row, ReportSpec spec) {
        return firstNonNull(row.get(spec.getAmountFieldName()), row.get(ReportsConstants.FIELD_TXN_AMOUNT));
    }


    public static Object firstNonNull(Object... values) {
        for (Object v : values) {
            if (v != null) return v;
        }
        return null;
    }

    public static TransactionType normalizeRawType(Object v) {
        if (v == null) return null;
        try {
            return TransactionType.valueOf(v.toString());
        } catch (Exception e) {
            return null;
        }
    }

    public static TransactionStatus normalizeStatus(Object v) {
        if (v == null) return null;
        try {
            return TransactionStatus.valueOf(v.toString());
        } catch (Exception e) {
            return null;
        }
    }

    public static NetworkType normalizeNetwork(Object v) {
        if (v == null) return null;
        String s = v.toString();
        if (s.startsWith(ReportsConstants.NETWORK_PREFIX_VISA)) {
            return NetworkType.VISA;
        }
        if (s.startsWith(ReportsConstants.NETWORK_PREFIX_MC)) {
            return NetworkType.MC;
        }
        if (s.startsWith(ReportsConstants.NETWORK_PREFIX_RUPAY)) {
            return NetworkType.RUPAY;
        }
        if (s.startsWith(ReportsConstants.NETWORK_PREFIX_UPI)) {
            return NetworkType.UPI_NPCI;
        }
        return null;
    }

    public static BigDecimal safeToBigDecimal(Object value) {
        if (value == null) return BigDecimal.ZERO;
        try {
            if (value instanceof BigDecimal) {
                return (BigDecimal) value;
            }
            if (value instanceof Number) {
                return BigDecimal.valueOf(((Number) value).doubleValue());
            }
            String s = value.toString().trim();
            if (s.isEmpty()) return BigDecimal.ZERO;
            return new BigDecimal(s);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
