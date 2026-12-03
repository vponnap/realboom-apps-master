package com.railcab.reports.setup.importconfig.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class XlsxWorkbookReader {

	private final DataFormatter dataFormatter = new DataFormatter(Locale.ROOT);

	public Workbook open(MultipartFile file) throws IOException {
		try (InputStream inputStream = file.getInputStream()) {
			return WorkbookFactory.create(inputStream);
		}
	}

	public List<Map<String, String>> readSheet(Workbook workbook, String sheetName) {
		Sheet sheet = workbook.getSheet(sheetName);
		if (sheet == null) {
			return Collections.emptyList();
		}
		Row headerRow = sheet.getRow(sheet.getFirstRowNum());
		if (headerRow == null) {
			return Collections.emptyList();
		}
		Map<Integer, String> headers = new LinkedHashMap<>();
		for (Cell cell : headerRow) {
			String header = normalizeHeader(text(cell));
			if (!header.isBlank()) {
				headers.put(cell.getColumnIndex(), header);
			}
		}
		List<Map<String, String>> rows = new ArrayList<>();
		for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
			Row row = sheet.getRow(i);
			if (row == null) {
				continue;
			}
			Map<String, String> values = new LinkedHashMap<>();
			for (Map.Entry<Integer, String> header : headers.entrySet()) {
				values.put(header.getValue(), text(row.getCell(header.getKey(), Row.MissingCellPolicy.RETURN_BLANK_AS_NULL)));
			}
			if (values.values().stream().anyMatch(value -> value != null && !value.isBlank())) {
				values.put("_rownumber", String.valueOf(i + 1));
				rows.add(values);
			}
		}
		return rows;
	}

	public Optional<Map<String, String>> firstRow(Workbook workbook, String sheetName) {
		return readSheet(workbook, sheetName).stream().findFirst();
	}

	public String value(Map<String, String> row, String key) {
		if (row == null || key == null) {
			return null;
		}
		return row.get(normalizeHeader(key));
	}

	public boolean bool(Map<String, String> row, String key, boolean defaultValue) {
		String value = value(row, key);
		if (value == null || value.isBlank()) {
			return defaultValue;
		}
		String normalized = value.trim().toLowerCase(Locale.ROOT);
		return normalized.equals("true") || normalized.equals("yes") || normalized.equals("y") || normalized.equals("1");
	}

	public Integer integer(Map<String, String> row, String key) {
		String value = value(row, key);
		if (value == null || value.isBlank()) {
			return null;
		}
		return Integer.valueOf(stripDecimal(value));
	}

	public Long longValue(Map<String, String> row, String key) {
		String value = value(row, key);
		if (value == null || value.isBlank()) {
			return null;
		}
		return Long.valueOf(stripDecimal(value));
	}

	public LocalDate localDate(Map<String, String> row, String key) {
		String value = value(row, key);
		if (value == null || value.isBlank()) {
			return null;
		}
		return LocalDate.parse(value.trim());
	}

	public <E extends Enum<E>> E enumValue(Map<String, String> row, String key, Class<E> enumType) {
		String value = value(row, key);
		return enumValue(value, enumType);
	}

	public <E extends Enum<E>> E enumValue(String value, Class<E> enumType) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return Enum.valueOf(enumType, value.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT));
	}

	public <E extends Enum<E>> List<E> enumList(Map<String, String> row, String key, Class<E> enumType) {
		return split(value(row, key)).stream().map(value -> enumValue(value, enumType)).filter(Objects::nonNull).toList();
	}

	public List<String> split(String value) {
		if (value == null || value.isBlank()) {
			return Collections.emptyList();
		}
		return Arrays.stream(value.split(",")).map(String::trim).filter(item -> !item.isBlank()).collect(Collectors.toList());
	}

	public void validateZone(String zoneId) {
		if (zoneId != null && !zoneId.isBlank()) {
			ZoneId.of(zoneId);
		}
	}

	private String text(Cell cell) {
		return cell == null ? "" : dataFormatter.formatCellValue(cell).trim();
	}

	private String normalizeHeader(String header) {
		return header == null ? "" : header.trim().toLowerCase(Locale.ROOT);
	}

	private String stripDecimal(String value) {
		String trimmed = value.trim();
		return trimmed.endsWith(".0") ? trimmed.substring(0, trimmed.length() - 2) : trimmed;
	}
}
