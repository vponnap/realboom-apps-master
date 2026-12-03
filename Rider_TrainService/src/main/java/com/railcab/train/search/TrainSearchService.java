package com.railcab.train.search;

import com.railcab.train.common.TrainException;
import com.railcab.train.irctc.ConcurrencyUtils;
import com.railcab.train.irctc.DurationUtils;
import com.railcab.train.search.AvailabilityAssembler.ClassQuota;
import com.railcab.train.search.dto.ClassData;
import com.railcab.train.search.dto.QuotaAvailability;
import com.railcab.train.search.dto.TrainAvailabilityResponse;
import com.railcab.train.search.dto.TrainSearchItem;
import com.railcab.train.search.dto.TrainSearchMeta;
import com.railcab.train.search.dto.TrainSearchPayload;
import com.railcab.train.station.StationDirectory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Multi-train search and single-train availability. The per-train work (schedule, then one IRCTC
 * availability call per class and quota) fans out on virtual threads under an overall deadline;
 * trains that do not finish in time are returned as partial stubs.
 */
@Service
public class TrainSearchService implements TrainSearchUseCase {

    private final TrainListFetcher trainListFetcher;
    private final ScheduleFetcher scheduleFetcher;
    private final AvailabilityFetcher availabilityFetcher;
    private final StationDirectory stationDirectory;

    public TrainSearchService(TrainListFetcher trainListFetcher, ScheduleFetcher scheduleFetcher,
                              AvailabilityFetcher availabilityFetcher, StationDirectory stationDirectory) {
        this.trainListFetcher = trainListFetcher;
        this.scheduleFetcher = scheduleFetcher;
        this.availabilityFetcher = availabilityFetcher;
        this.stationDirectory = stationDirectory;
    }

    @Override
    public TrainSearchPayload search(SearchInput input) {
        String frm = input.from();
        String to = input.to();
        String date = input.date();
        List<String> quotas = input.quotas();
        boolean applyFilters = input.hideUnavailable();

        long startMs = System.currentTimeMillis();
        List<TrainListFetcher.TrainListItem> trains = trainListFetcher.fetch(frm, to, date);
        int totalTrainsCount = trains.size();

        List<TrainSearchItem> results;
        if (trains.isEmpty()) {
            results = List.of();
        } else {
            long deadlineMs = startMs + SearchConstants.SEARCH_DEADLINE_MS;

            if (System.currentTimeMillis() < deadlineMs - SearchConstants.SCHEDULE_MARGIN_MS) {
                List<Supplier<ScheduleFetcher.ScheduleData>> prefetch = new ArrayList<>();
                for (TrainListFetcher.TrainListItem t : trains) {
                    prefetch.add(() -> scheduleFetcher.fetch(t.trainNumber(), date));
                }
                ConcurrencyUtils.runWithConcurrency(prefetch, SearchConstants.MAX_WORKERS_SCHEDULE);
            }

            List<Supplier<TrainSearchItem>> thunks = new ArrayList<>();
            for (TrainListFetcher.TrainListItem train : trains) {
                thunks.add(() -> buildTrainItem(train, date, quotas, frm, to, deadlineMs, applyFilters));
            }
            List<TrainSearchItem> all = ConcurrencyUtils.runWithConcurrency(thunks, SearchConstants.MAX_WORKERS_TRAINS);

            results = new ArrayList<>();
            for (TrainSearchItem item : all) {
                if (item == null) {
                    continue;
                }
                if (!applyFilters || !item.classes().isEmpty() || Boolean.TRUE.equals(item.partial())) {
                    results.add(item);
                }
            }
        }

        List<TrainSearchItem> sorted = new ArrayList<>(results);
        sorted.sort((a, b) -> {
            if (a.startTime() == null && b.startTime() == null) {
                return 0;
            }
            if (a.startTime() == null) {
                return 1;
            }
            if (b.startTime() == null) {
                return -1;
            }
            return a.startTime().compareTo(b.startTime());
        });

        Map<String, String> codeMap = stationDirectory.codeToNameMap();
        List<TrainSearchItem> withNames = new ArrayList<>();
        for (TrainSearchItem t : sorted) {
            withNames.add(new TrainSearchItem(
                    t.trainNo(), t.trainName(), t.distance(), t.fromStationCode(), t.toStationCode(),
                    t.availableClasses(), t.startTime(), t.endTime(), t.startDate(), t.endDate(),
                    t.travelDurationMinutes(), t.travelDurationText(), t.runningDays(), t.rating(),
                    t.classes(), t.partial(),
                    codeMap.getOrDefault(t.fromStationCode(), t.fromStationCode()),
                    codeMap.getOrDefault(t.toStationCode(), t.toStationCode())));
        }

        double elapsedSeconds = (System.currentTimeMillis() - startMs) / 1000.0;
        return new TrainSearchPayload(withNames, buildMeta(withNames, totalTrainsCount, frm, to, date, quotas, elapsedSeconds));
    }

    /** Builds the run summary. Package-private for tests. */
    static TrainSearchMeta buildMeta(List<TrainSearchItem> items, int totalTrains, String frm, String to, String date,
                                     List<String> quotas, double elapsedSeconds) {
        int totalClasses = 0;
        int trainsWithData = 0;
        int classesWithData = 0;
        int trainsWithSchedule = 0;
        for (TrainSearchItem t : items) {
            totalClasses += t.classes().size();
            boolean anyData = false;
            for (ClassData c : t.classes()) {
                for (QuotaAvailability q : c.quotas().values()) {
                    if (q.dataFetched()) {
                        classesWithData++;
                        anyData = true;
                    }
                }
            }
            if (anyData) {
                trainsWithData++;
            }
            if (t.startTime() != null) {
                trainsWithSchedule++;
            }
        }
        return new TrainSearchMeta(
                totalTrains,
                items.size(),
                trainsWithData,
                trainsWithSchedule,
                items.size() - trainsWithData,
                totalClasses,
                classesWithData,
                totalClasses - classesWithData,
                totalClasses > 0 ? String.format(Locale.ROOT, "%.1f%%", (classesWithData * 100.0) / totalClasses) : "0.0%",
                String.format(Locale.ROOT, "%.2fs", elapsedSeconds),
                frm, to, date, quotas,
                elapsedSeconds < 1.0);
    }

    private TrainSearchItem buildTrainItem(TrainListFetcher.TrainListItem train, String date, List<String> quotas,
                                           String frm, String to, long deadlineMs, boolean applyFilters) {
        String trainNo = train.trainNumber();
        List<String> avlClasses = train.avlClasses() == null ? List.of() : train.avlClasses();
        String trainFrom = train.fromStnCode() != null ? train.fromStnCode() : frm;
        String trainTo = train.toStnCode() != null ? train.toStnCode() : to;

        if (System.currentTimeMillis() >= deadlineMs - SearchConstants.AVAILABILITY_MARGIN_MS) {
            List<ClassData> stubClasses = new ArrayList<>();
            for (String cls : avlClasses) {
                stubClasses.add(new ClassData(cls, AvailabilityAssembler.placeholders(quotas)));
            }
            return new TrainSearchItem(trainNo, orEmpty(train.trainName()), train.distance(),
                    trainFrom, trainTo, avlClasses,
                    null, null, null, null, null, null, List.of(), null, stubClasses, true, null, null);
        }

        String startTime = normalizeTimeField(train.departureTime());
        String endTime = normalizeTimeField(train.arrivalTime());

        DurationUtils.Parsed duration = DurationUtils.parseDurationString(train.duration());
        Integer travelMinutes = duration.minutes();
        String travelText = duration.text();

        String startDate = null;
        String endDate = null;
        List<String> runningDays = List.of();

        if (System.currentTimeMillis() < deadlineMs - SearchConstants.SCHEDULE_MARGIN_MS) {
            ScheduleFetcher.ScheduleData schedule = scheduleFetcher.fetch(trainNo, date);
            if (schedule != null) {
                runningDays = schedule.runningDays();

                Map<String, ScheduleFetcher.StationEntry> stnMap = new HashMap<>();
                for (ScheduleFetcher.StationEntry s : schedule.stationList()) {
                    if (s.stationCode() != null) {
                        stnMap.put(s.stationCode(), s);
                    }
                }
                ScheduleFetcher.StationEntry frmStn = stnMap.getOrDefault(trainFrom, stnMap.get(frm));
                ScheduleFetcher.StationEntry toStn = stnMap.getOrDefault(trainTo, stnMap.get(to));

                if (frmStn != null && toStn != null) {
                    int dayDiff = Math.max(0, nz(toStn.dayCount(), 1) - nz(frmStn.dayCount(), 1));
                    if (startTime != null && endTime != null) {
                        DurationUtils.Parsed d2 = DurationUtils.calculateDurationWithDaycount(startTime, endTime, dayDiff);
                        if (d2.minutes() != null) {
                            travelMinutes = d2.minutes();
                            travelText = d2.text();
                        }
                    }
                    try {
                        LocalDate journeyDate = LocalDate.of(
                                Integer.parseInt(date.substring(0, 4)),
                                Integer.parseInt(date.substring(4, 6)),
                                Integer.parseInt(date.substring(6, 8)));
                        startDate = journeyDate.toString();
                        endDate = journeyDate.plusDays(dayDiff).toString();
                    } catch (RuntimeException ignored) {
                        // date was validated upstream; leave the dates null if it somehow is not
                    }
                }
            }
        }

        List<ClassQuota> pairs = new ArrayList<>();
        if (!avlClasses.isEmpty() && System.currentTimeMillis() < deadlineMs - SearchConstants.AVAILABILITY_MARGIN_MS) {
            for (String cls : avlClasses) {
                if (System.currentTimeMillis() >= deadlineMs - SearchConstants.PAIR_MARGIN_MS) {
                    break;
                }
                for (String quota : quotas) {
                    pairs.add(new ClassQuota(cls, quota));
                }
            }
        }
        List<QuotaAvailability> settled = fetchAll(trainNo, date, trainFrom, trainTo, pairs);

        List<ClassData> classes = AvailabilityAssembler.toClassData(
                avlClasses, AvailabilityAssembler.merge(avlClasses, quotas, pairs, settled));
        if (applyFilters) {
            classes = AvailabilityAssembler.hideUnavailable(classes);
        }

        return new TrainSearchItem(trainNo, orEmpty(train.trainName()), train.distance(), trainFrom, trainTo,
                avlClasses, startTime, endTime, startDate, endDate, travelMinutes, travelText, runningDays, null,
                classes, null, null, null);
    }

    private List<QuotaAvailability> fetchAll(String trainNo, String date, String from, String to, List<ClassQuota> pairs) {
        List<Supplier<QuotaAvailability>> tasks = new ArrayList<>();
        for (ClassQuota p : pairs) {
            tasks.add(() -> availabilityFetcher.fetch(trainNo, date, from, to, p.trainClass(), p.quota()));
        }
        return ConcurrencyUtils.runWithConcurrency(tasks, Math.max(1, tasks.size()));
    }

    private static String normalizeTimeField(String v) {
        if (v == null || v.equals("--") || v.equals("null")) {
            return null;
        }
        return v;
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static int nz(Integer v, int def) {
        return v == null ? def : v;
    }

    @Override
    public TrainAvailabilityResponse availability(AvailabilityInput input) {
        String trainNo = input.trainNo();
        String date = input.date();
        List<String> quotas = input.quotas();

        TrainListFetcher.TrainListItem train = null;
        for (TrainListFetcher.TrainListItem t : trainListFetcher.fetch(input.from(), input.to(), date)) {
            if (trainNo.equals(t.trainNumber())) {
                train = t;
                break;
            }
        }
        if (train == null) {
            throw TrainException.notFound("Train " + trainNo + " not found for " + input.from() + "->" + input.to() + " on " + date);
        }

        List<String> avlClasses = train.avlClasses() == null ? List.of() : train.avlClasses();
        String trainFrom = train.fromStnCode() != null ? train.fromStnCode() : input.from();
        String trainTo = train.toStnCode() != null ? train.toStnCode() : input.to();

        if (input.refresh()) {
            for (String cls : avlClasses) {
                for (String quota : quotas) {
                    availabilityFetcher.evict(trainNo, date, trainFrom, trainTo, cls, quota);
                }
            }
        }
        if (avlClasses.isEmpty()) {
            return new TrainAvailabilityResponse(trainNo, trainFrom, trainTo, date, List.of());
        }

        List<ClassQuota> pairs = AvailabilityAssembler.pairs(avlClasses, quotas);
        List<QuotaAvailability> settled = fetchAll(trainNo, date, trainFrom, trainTo, pairs);
        List<ClassData> classes = AvailabilityAssembler.toClassData(
                avlClasses, AvailabilityAssembler.merge(avlClasses, quotas, pairs, settled));
        return new TrainAvailabilityResponse(trainNo, trainFrom, trainTo, date, classes);
    }
}
