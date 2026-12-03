package com.railcab.reports.generation.reportformats.csv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class CsvDataParserUtil {

	private CsvDataParserUtil() {
	}

	/**
	 * Converts CSV InputStream into Iterator<Map<String,Object>> Header row becomes
	 * map keys
	 */
	public static Iterator<Map<String, Object>> parse(InputStream csvStream) throws IOException {

		BufferedReader reader = new BufferedReader(new InputStreamReader(csvStream, StandardCharsets.UTF_8));

		String headerLine = reader.readLine();
		if (headerLine == null) {
			return Collections.emptyIterator();
		}

		String[] headers = headerLine.split(",", -1);
		List<Map<String, Object>> rows = new ArrayList<>();

		String line;
		while ((line = reader.readLine()) != null) {
			String[] values = line.split(",", -1);
			Map<String, Object> row = new LinkedHashMap<>();

			for (int i = 0; i < headers.length; i++) {
				String key = headers[i].trim();
				String value = i < values.length ? values[i].trim() : null;
				row.put(key, value);
			}
			rows.add(row);
		}

		return rows.iterator();
	}

	public static Iterator<Map<String, Object>> remapCsvDataToOriginalFields(Iterator<Map<String, Object>> csvRows,
			ReportSpec spec) {

		// mongoField -> displayHeader
		Map<String, String> customized = spec.getCustomizedHeaderColumns();
		if (customized == null || customized.isEmpty()) {
			throw new IllegalStateException("customizedHeaderColumns is EMPTY");
		}

		// displayHeader -> mongoField
		Map<String, String> headerToField = new HashMap<>();
		for (Map.Entry<String, String> e : customized.entrySet()) {
			headerToField.put(e.getValue(), e.getKey());
		}

		List<Map<String, Object>> remapped = new ArrayList<>();

		while (csvRows.hasNext()) {
			Map<String, Object> csvRow = csvRows.next();
			Map<String, Object> mongoRow = new LinkedHashMap<>();

			for (Map.Entry<String, Object> entry : csvRow.entrySet()) {
				String csvHeader = entry.getKey();
				Object value = entry.getValue();

				String mongoField = headerToField.get(csvHeader);
				if (mongoField != null) {
					mongoRow.put(mongoField, value);
				}
			}

			if (!mongoRow.isEmpty()) {
				remapped.add(mongoRow);
			}
		}

		return remapped.iterator();
	}

	private static String normalize(String s) {
		if (s == null)
			return "";
		return s.trim().toLowerCase().replaceAll("\\s+", " ").replace("/", "").replace(".", "").replace("amt", "amount")
				.replace("nu", "number").replace("merchan", "merchant").replace("transact", "transaction")
				.replace("onus o", "onus offus");
	}

}
