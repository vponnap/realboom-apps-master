package com.railcab.train.irctc;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ports the date helpers in ../Backend/src/services/irctc.ts:
 * {@code normalizeDate} (accepts YYYYMMDD, DD-MM-YYYY/DD/MM/YYYY, or
 * YYYY-MM-DD, always returns YYYYMMDD or null) and {@code advanceDateByDays}
 * (used by the availability-calendar windowing).
 */
public final class IrctcDateUtils {

	private static final Pattern YYYYMMDD = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
	private static final Pattern DDMMYYYY = Pattern.compile("^(\\d{2})[/\\-](\\d{2})[/\\-](\\d{4})$");
	private static final Pattern YYYY_HYPHEN = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
	private static final DateTimeFormatter BASIC = DateTimeFormatter.ofPattern("yyyyMMdd");

	private IrctcDateUtils() {
	}

	public static String normalizeDate(String dateStr) {
		if (dateStr == null) return null;

		Matcher m1 = YYYYMMDD.matcher(dateStr);
		if (m1.matches()) {
			int y = Integer.parseInt(m1.group(1));
			int mo = Integer.parseInt(m1.group(2));
			int d = Integer.parseInt(m1.group(3));
			if (isValidDate(y, mo, d)) return dateStr;
		}

		Matcher m2 = DDMMYYYY.matcher(dateStr);
		if (m2.matches()) {
			int d = Integer.parseInt(m2.group(1));
			int mo = Integer.parseInt(m2.group(2));
			int y = Integer.parseInt(m2.group(3));
			if (isValidDate(y, mo, d)) return String.format("%04d%02d%02d", y, mo, d);
		}

		Matcher m3 = YYYY_HYPHEN.matcher(dateStr);
		if (m3.matches()) {
			int y = Integer.parseInt(m3.group(1));
			int mo = Integer.parseInt(m3.group(2));
			int d = Integer.parseInt(m3.group(3));
			if (isValidDate(y, mo, d)) return String.format("%04d%02d%02d", y, mo, d);
		}

		return null;
	}

	private static boolean isValidDate(int y, int m, int d) {
		try {
			LocalDate.of(y, m, d);
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	/** Mirrors {@code advanceDateByDays}: adds `days` to a YYYYMMDD date, returns YYYYMMDD. */
	public static String advanceDateByDays(String dateStr, int days) {
		int y = Integer.parseInt(dateStr.substring(0, 4));
		int mo = Integer.parseInt(dateStr.substring(4, 6));
		int d = Integer.parseInt(dateStr.substring(6, 8));
		LocalDate dt = LocalDate.of(y, mo, 1).plusDays(d - 1L).plusDays(days);
		return dt.format(BASIC);
	}
}
