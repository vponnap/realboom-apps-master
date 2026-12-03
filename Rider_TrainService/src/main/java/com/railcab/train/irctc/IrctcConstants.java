package com.railcab.train.irctc;

import java.time.Duration;
import java.util.List;

/**
 * Ports the static IRCTC dropdown constants scattered across
 * ../Backend/src/services/irctc.ts (IRCTC_GENDERS) and
 * ../Backend/src/schemas/user/trains.ts (IRCTC_QUOTAS, RESERVATION_CHOICES)
 * — consolidated here since they're reused by multiple route files
 * (user/public.ts, driver/public.ts, user/booking.ts).
 */
public final class IrctcConstants {

	private IrctcConstants() {
	}

	public record GenderOption(String code, String label) {
	}

	public record QuotaOption(String code, String name) {
	}

	public record ReservationChoice(int code, String name) {
	}

	/** Source: NGET B2C webservice API doc, TravelUsers.gender allowed values. */
	public static final List<GenderOption> GENDERS = List.of(
			new GenderOption("M", "Male"),
			new GenderOption("F", "Female"),
			new GenderOption("T", "Transgender")
	);

	/** Source: NGET B2C webservice API doc (18 Apr 2023), TrainBtwnStnsRespDto.quotaList. */
	public static final List<QuotaOption> QUOTAS = List.of(
			new QuotaOption("GN", "General"),
			new QuotaOption("TQ", "Tatkal"),
			new QuotaOption("PT", "Premium Tatkal"),
			new QuotaOption("LD", "Ladies"),
			new QuotaOption("HP", "Physically Handicapped")
	);

	public static final List<ReservationChoice> RESERVATION_CHOICES = List.of(
			new ReservationChoice(1, "Book only if all berths are allotted in same coach"),
			new ReservationChoice(2, "Book only if at least 1 lower berth is allotted"),
			new ReservationChoice(3, "Book only if 2 lower berths are allotted"),
			new ReservationChoice(4, "Only Confirm"),
			new ReservationChoice(5, "Only Confirm and in same coach"),
			new ReservationChoice(6, "Only Confirm and 1 lower berth"),
			new ReservationChoice(7, "Only Confirm and 2 lower berths"),
			new ReservationChoice(99, "No choice")
	);

	/** IRCTC booking details path (under the ticket base URL); the client transaction id follows. */
	public static final String PATH_BOOKING_DETAILS = "/bookingdetails/";
	/** IRCTC PNR enquiry path (under the base URL); the PNR follows. */
	public static final String PATH_PNR_ENQUIRY = "/pnrenquiry/";
	public static final Duration BOOKING_DETAILS_TIMEOUT = Duration.ofSeconds(10);
	public static final Duration PNR_ENQUIRY_TIMEOUT = Duration.ofSeconds(5);
	/** Scheme prefix of the IRCTC basic auth header value. */
	public static final String BASIC_AUTH_PREFIX = "Basic ";
	/** User-Agent sent on every IRCTC call. */
	public static final String USER_AGENT = "railcab-train/1.0";
	/** Circuit breaker instance guarding IRCTC calls. */
	public static final String CIRCUIT_BREAKER_NAME = "irctc";
	/** IRCTC passenger current status meaning confirmed. */
	public static final String PASSENGER_CONFIRMED = "CNF";
}
