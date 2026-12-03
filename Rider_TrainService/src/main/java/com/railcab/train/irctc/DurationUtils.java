package com.railcab.train.irctc;

/**
 * Ports the duration-parsing helpers in ../Backend/src/services/irctc.ts:
 * {@code parseDurationString} and {@code calculateDurationWithDaycount}.
 */
public final class DurationUtils {

	private DurationUtils() {
	}

	public record Parsed(Integer minutes, String text) {
		public static final Parsed EMPTY = new Parsed(null, null);
	}

	/** Mirrors {@code parseDurationString}: parses an "H:MM" IRCTC duration string. */
	public static Parsed parseDurationString(String s) {
		if (s == null || s.isBlank() || s.equals("--")) return Parsed.EMPTY;
		String[] parts = s.trim().split(":");
		if (parts.length != 2) return Parsed.EMPTY;
		try {
			int h = Integer.parseInt(parts[0].trim());
			int m = Integer.parseInt(parts[1].trim());
			return new Parsed(h * 60 + m, h + "h:" + m + "m");
		} catch (NumberFormatException e) {
			return Parsed.EMPTY;
		}
	}

	/** Mirrors {@code calculateDurationWithDaycount}: derives duration from HH:MM start/end + day offset. */
	public static Parsed calculateDurationWithDaycount(String startTime, String endTime, int dayDiff) {
		if (startTime == null || endTime == null) return Parsed.EMPTY;
		try {
			String[] sp = startTime.split(":");
			String[] ep = endTime.split(":");
			int sh = Integer.parseInt(sp[0].trim());
			int sm = Integer.parseInt(sp[1].trim());
			int eh = Integer.parseInt(ep[0].trim());
			int em = Integer.parseInt(ep[1].trim());
			int diff = eh * 60 + em + dayDiff * 24 * 60 - (sh * 60 + sm);
			if (diff < 0) return Parsed.EMPTY;
			return new Parsed(diff, (diff / 60) + "h:" + (diff % 60) + "m");
		} catch (Exception e) {
			return Parsed.EMPTY;
		}
	}
}
