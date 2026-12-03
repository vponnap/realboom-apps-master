package com.railcab.train.search;

import com.railcab.train.irctc.ConcurrencyUtils;
import com.railcab.train.irctc.IrctcDateUtils;
import com.railcab.train.search.dto.AvailabilityCalendarResponse;
import com.railcab.train.search.dto.AvailabilityEntry;
import com.railcab.train.search.dto.QuotaAvailability;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * Availability of one class/quota across the advance reservation period. IRCTC returns about six days
 * per call, so the first call also yields the period length and the remaining windows are fetched in
 * parallel and stitched together by date.
 */
@Service
public class TrainAvailabilityCalendarService {

    private final AvailabilityFetcher availabilityFetcher;

    public TrainAvailabilityCalendarService(AvailabilityFetcher availabilityFetcher) {
        this.availabilityFetcher = availabilityFetcher;
    }

    /**
     * Builds the calendar. Inputs must be validated.
     *
     * @throws com.railcab.train.common.TrainException when the first IRCTC call fails (504, 503 or 502).
     *         Later windows that fail are simply missing from the result.
     */
    public AvailabilityCalendarResponse fetch(String trainNo, String frm, String to, String startDate, String cls, String quota) {
        QuotaAvailability first = availabilityFetcher.fetchOrThrow(trainNo, startDate, frm, to, cls, quota);

        int maxArpDays = first.maxARPDays() != null && first.maxARPDays() > 0
                ? Math.min(first.maxARPDays(), SearchConstants.CALENDAR_MAX_ARP_DAYS)
                : SearchConstants.CALENDAR_DEFAULT_ARP_DAYS;

        List<Supplier<QuotaAvailability>> thunks = new ArrayList<>();
        for (int offset = SearchConstants.CALENDAR_WINDOW_DAYS; offset < maxArpDays; offset += SearchConstants.CALENDAR_WINDOW_DAYS) {
            String d = IrctcDateUtils.advanceDateByDays(startDate, offset);
            thunks.add(() -> availabilityFetcher.fetch(trainNo, d, frm, to, cls, quota));
        }
        List<QuotaAvailability> rest = ConcurrencyUtils.runWithConcurrency(thunks, SearchConstants.MAX_WORKERS_CALENDAR);

        return assemble(trainNo, frm, to, cls, quota, startDate, maxArpDays, first, rest);
    }

    /** Merges the windows into one date-sorted calendar. Package-private for tests. */
    static AvailabilityCalendarResponse assemble(String trainNo, String frm, String to, String cls, String quota,
                                                 String startDate, int maxArpDays, QuotaAvailability first,
                                                 List<QuotaAvailability> rest) {
        List<AvailabilityEntry> all = new ArrayList<>(first.availability());
        for (QuotaAvailability r : rest) {
            if (r != null) {
                all.addAll(r.availability());
            }
        }
        all.sort(Comparator.comparingLong(TrainAvailabilityCalendarService::epochDay));
        return new AvailabilityCalendarResponse(trainNo, frm, to, cls, quota, startDate, maxArpDays, all,
                first.fare(), first.baseFare(), first.tatkalFare());
    }

    /** IRCTC sends availability dates as "D-M-YYYY"; unparsable dates sort first. */
    private static long epochDay(AvailabilityEntry e) {
        String s = e.availablityDate();
        if (s == null) {
            return 0;
        }
        String[] parts = s.split("-");
        if (parts.length != 3) {
            return 0;
        }
        try {
            return LocalDate.of(Integer.parseInt(parts[2].trim()), Integer.parseInt(parts[1].trim()),
                    Integer.parseInt(parts[0].trim())).toEpochDay();
        } catch (RuntimeException ex) {
            return 0;
        }
    }
}
