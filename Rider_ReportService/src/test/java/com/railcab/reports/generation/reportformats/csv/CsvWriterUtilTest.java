package com.railcab.reports.generation.reportformats.csv;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

class CsvWriterUtilTest {

	private static Map<String, Object> row(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			m.put((String) kv[i], kv[i + 1]);
		}
		return m;
	}

	private static ReportSpec spec() {
		ReportSpec spec = new ReportSpec();
		spec.setReportType(ReportTypeEnum.GENERAL);
		spec.setOutputFileName("out.csv");
		return spec;
	}

	private static String run(List<Map<String, Object>> rows, ReportSpec spec) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		CsvWriterUtil.writeCsv(rows.iterator(), out, null, spec, "out.csv");
		return out.toString(StandardCharsets.UTF_8);
	}

	@Test
	void writesDefaultHeadersAndRowsWithTotals() {
		ReportSpec spec = spec();
		spec.setHeaderColumns(List.of("id", "amount"));
		spec.setAmountFieldName("amount");
		spec.setMdrAmountFieldName("mdr");
		spec.setNetAmountFieldName("net");
		spec.setGstAmountFieldName("gst");
		spec.setNetPayableAmountFieldName("pay");

		String csv = run(List.of(row("id", "a", "amount", 10, "mdr", 1, "net", 9, "gst", 2, "pay", 7),
				row("id", "b", "amount", "5.5", "mdr", null, "net", 1, "gst", 1, "pay", 1)), spec);

		assertTrue(csv.contains("id,amount"));
		assertTrue(csv.contains("a,10"));
		assertTrue(csv.contains("b,5.5"));
		assertTrue(csv.contains(",2"), "total count row");
		assertTrue(csv.contains("15.5"), "summed transaction amount");
		assertFalse(csv.contains("\r"), "LF record separator");
	}

	@Test
	void customHeadersUseDisplayNamesAndFlattenRelationalKeys() {
		ReportSpec spec = spec();
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("merchant.name", "Merchant");
		headers.put("amt", "Amount");
		spec.setCustomizedHeaderColumns(headers);
		spec.setRelationalJoin(true);

		String csv = run(List.of(row("merchant_name", "Acme", "amt", 3)), spec);
		assertTrue(csv.contains("Merchant,Amount"));
		assertTrue(csv.contains("Acme,3"));

		spec.setRelationalJoin(false);
		String csv2 = run(List.of(row("merchant.name", "Acme", "amt", 3)), spec);
		assertTrue(csv2.contains("Acme,3"));
	}

	@Test
	void multiCollectionHeadersUseFirstCollection() {
		ReportSpec spec = spec();
		Map<String, Map<String, String>> multi = new LinkedHashMap<>();
		Map<String, String> first = new LinkedHashMap<>();
		first.put("k", "Key");
		multi.put("c1", first);
		multi.put("c2", Map.of("z", "Zed"));
		spec.setMultiCollectionHeaderColumns(multi);
		String csv = run(List.of(row("k", "v", "z", "ignored")), spec);
		assertTrue(csv.contains("Key"));
		assertTrue(csv.contains("v"));
		assertFalse(csv.contains("Zed"));
	}

	@Test
	void headersAreDerivedFromFirstRowWhenNotConfigured() {
		ReportSpec spec = spec();
		String csv = run(List.of(row("a", 1, "b", Map.of("c", 2)), row("a", 3, "b", Map.of("c", 4))), spec);
		assertTrue(csv.contains("a,b_c"));
		assertTrue(csv.contains("1,2"));
		assertTrue(csv.contains("3,4"));
	}

	@Test
	void noRowsAndNoHeadersIsRejected() {
		ReportSpec spec = spec();
		assertThrows(IllegalArgumentException.class, () -> run(List.of(), spec));
	}

	@Test
	void nullArgumentsAndUnsupportedTypesAreRejected() {
		ReportSpec spec = spec();
		spec.setHeaderColumns(List.of("a"));
		assertThrows(NullPointerException.class,
				() -> CsvWriterUtil.writeCsv(null, new ByteArrayOutputStream(), null, spec, "f"));
		assertThrows(NullPointerException.class,
				() -> CsvWriterUtil.writeCsv(new ArrayList<Map<String, Object>>().iterator(), null, null, spec, "f"));
		ReportSpec pdfLike = spec();
		pdfLike.setReportType(ReportTypeEnum.SUMMARY);
		pdfLike.setHeaderColumns(List.of("a"));
		assertThrows(IllegalArgumentException.class,
				() -> CsvWriterUtil.writeCsv(new ArrayList<Map<String, Object>>().iterator(), new ByteArrayOutputStream(),
						null, pdfLike, "f"));
	}

	@Test
	void flushesInBatchesForLargeInputs() {
		ReportSpec spec = spec();
		spec.setHeaderColumns(List.of("n"));
		List<Map<String, Object>> rows = new ArrayList<>();
		for (int i = 0; i < 2500; i++) {
			rows.add(row("n", i));
		}
		String csv = run(rows, spec);
		assertTrue(csv.contains("\n2499\n"));
		assertTrue(csv.contains("2500"));
	}

	@Test
	void ioFailureIsWrappedInRuntimeException() {
		ReportSpec spec = spec();
		spec.setHeaderColumns(List.of("a"));
		OutputStream failing = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				throw new IOException("disk full");
			}
		};
		Iterator<Map<String, Object>> it = List.of(row("a", 1)).iterator();
		RuntimeException ex = assertThrows(RuntimeException.class,
				() -> CsvWriterUtil.writeCsv(it, failing, null, spec, "f"));
		assertInstanceOf(IOException.class, ex.getCause());
	}
}
