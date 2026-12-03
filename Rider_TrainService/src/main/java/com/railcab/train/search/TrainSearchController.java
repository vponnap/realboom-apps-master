package com.railcab.train.search;

import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.TrainException;
import com.railcab.train.station.StationDirectory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public, rate limited train search endpoints. Every endpoint is a GET; every user supplied value is
 * validated by {@link SearchInputValidator} before it can reach an IRCTC URL.
 */
@RestController
@RequestMapping("/api/v1/train/search")
@Tag(name = "Train search", description = "Public train search: trains between stations, availability, schedule, PNR status.")
public class TrainSearchController {

    private final TrainSearchUseCase searchUseCase;
    private final TrainAvailabilityCalendarService calendarService;
    private final TrainBoardingStationsService boardingStationsService;
    private final TrainPnrService pnrService;
    private final TrainGstPinService gstPinService;
    private final TrainScheduleEnquiryService scheduleService;
    private final StationDirectory stationDirectory;
    private final SearchRateLimiter rateLimiter;

    public TrainSearchController(TrainSearchUseCase searchUseCase, TrainAvailabilityCalendarService calendarService,
                                 TrainBoardingStationsService boardingStationsService, TrainPnrService pnrService,
                                 TrainGstPinService gstPinService, TrainScheduleEnquiryService scheduleService,
                                 StationDirectory stationDirectory, SearchRateLimiter rateLimiter) {
        this.searchUseCase = searchUseCase;
        this.calendarService = calendarService;
        this.boardingStationsService = boardingStationsService;
        this.pnrService = pnrService;
        this.gstPinService = gstPinService;
        this.scheduleService = scheduleService;
        this.stationDirectory = stationDirectory;
        this.rateLimiter = rateLimiter;
    }

    @Operation(summary = "Search trains between two stations",
            description = "Trains with timings and per-class, per-quota availability. Query: from, to, date, quota (repeatable), hideUnavailable.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Search result"),
            @ApiResponse(responseCode = "400", description = "Invalid or missing parameter"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/search")
    public ResponseEntity<CommonResponseObject> search(
            HttpServletRequest request,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String date,
            @RequestParam(name = "quota", required = false) List<String> quota,
            @RequestParam(required = false, defaultValue = "false") String hideUnavailable) {
        checkRateLimit(request);
        String frm = SearchInputValidator.trim(from);
        String dest = SearchInputValidator.trim(to);
        String dateRaw = SearchInputValidator.trim(date);
        SearchInputValidator.requireAll("from, to, date", frm, dest, dateRaw);
        TrainSearchUseCase.SearchInput input = new TrainSearchUseCase.SearchInput(
                SearchInputValidator.stationCode(frm, "from"),
                SearchInputValidator.stationCode(dest, "to"),
                SearchInputValidator.date(dateRaw),
                SearchInputValidator.quotas(quota),
                "true".equals(SearchInputValidator.trim(hideUnavailable)));
        return ResponseEntity.ok(CommonResponseObject.success(searchUseCase.search(input)));
    }

    @Operation(summary = "Station autocomplete", description = "Stations whose name or code matches q (2 to 50 characters). limit 1..20, default 10.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Matching stations"),
            @ApiResponse(responseCode = "400", description = "Query too short or too long"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded")
    })
    @GetMapping("/stations")
    public ResponseEntity<CommonResponseObject> stations(
            HttpServletRequest request,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "10") String limit) {
        checkRateLimit(request);
        String query = SearchInputValidator.stationQuery(q);
        int bounded = SearchInputValidator.stationLimit(limit);
        return ResponseEntity.ok(CommonResponseObject.success(stationDirectory.search(query, bounded)));
    }

    @Operation(summary = "Boarding stations of a train",
            description = "Stations where the train can be boarded for the given journey, with timings.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Boarding stations"),
            @ApiResponse(responseCode = "400", description = "Invalid path parameter"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/boarding-stations/{trainNo}/{journeyDate}/{fromStn}/{toStn}/{jClass}")
    public ResponseEntity<CommonResponseObject> boardingStations(
            HttpServletRequest request,
            @PathVariable String trainNo,
            @PathVariable String journeyDate,
            @PathVariable String fromStn,
            @PathVariable String toStn,
            @PathVariable String jClass) {
        checkRateLimit(request);
        return ResponseEntity.ok(CommonResponseObject.success(boardingStationsService.fetch(
                SearchInputValidator.trainNo(trainNo),
                SearchInputValidator.date(journeyDate),
                SearchInputValidator.stationCode(fromStn, "fromStn"),
                SearchInputValidator.stationCode(toStn, "toStn"),
                SearchInputValidator.trainClass(jClass))));
    }

    @Operation(summary = "PNR status", description = "Status of a 10 digit PNR, with station names added. The response is a PnrStatusResponse: documented core fields plus any other IRCTC field, flat.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PNR status"),
            @ApiResponse(responseCode = "400", description = "PNR is not 10 digits"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/pnr/{pnr}")
    public ResponseEntity<CommonResponseObject> pnr(HttpServletRequest request, @PathVariable String pnr) {
        checkRateLimit(request);
        return ResponseEntity.ok(CommonResponseObject.success(pnrService.lookupStatus(SearchInputValidator.pnr(pnr))));
    }

    @Operation(summary = "State and cities for a GST pin code", description = "6 digit pin code.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "State and city lists"),
            @ApiResponse(responseCode = "400", description = "Pin code is not 6 digits"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/gst-pin/{pincode}")
    public ResponseEntity<CommonResponseObject> gstPin(HttpServletRequest request, @PathVariable String pincode) {
        checkRateLimit(request);
        return ResponseEntity.ok(CommonResponseObject.success(gstPinService.fetch(SearchInputValidator.pinCode(pincode))));
    }

    @Operation(summary = "Real-time availability of a train",
            description = "Query: from, to, date, quota (repeatable), refresh (true bypasses the cache).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Availability per class and quota"),
            @ApiResponse(responseCode = "400", description = "Invalid or missing parameter"),
            @ApiResponse(responseCode = "404", description = "Train not found for the route and date"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/{trainNo}/availability")
    public ResponseEntity<CommonResponseObject> availability(
            HttpServletRequest request,
            @PathVariable String trainNo,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String date,
            @RequestParam(name = "quota", required = false) List<String> quota,
            @RequestParam(required = false, defaultValue = "false") String refresh) {
        checkRateLimit(request);
        String frm = SearchInputValidator.trim(from);
        String dest = SearchInputValidator.trim(to);
        String dateRaw = SearchInputValidator.trim(date);
        SearchInputValidator.requireAll("trainNo, from, to, date", trainNo, frm, dest, dateRaw);
        TrainSearchUseCase.AvailabilityInput input = new TrainSearchUseCase.AvailabilityInput(
                SearchInputValidator.trainNo(trainNo),
                SearchInputValidator.stationCode(frm, "from"),
                SearchInputValidator.stationCode(dest, "to"),
                SearchInputValidator.date(dateRaw),
                SearchInputValidator.quotas(quota),
                "true".equals(SearchInputValidator.trim(refresh)));
        return ResponseEntity.ok(CommonResponseObject.success(searchUseCase.availability(input)));
    }

    @Operation(summary = "Availability calendar of a train",
            description = "Availability across the advance reservation period. Query: from, to, date, class, quota (default GN).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Calendar"),
            @ApiResponse(responseCode = "400", description = "Invalid or missing parameter"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/{trainNo}/availability-calendar")
    public ResponseEntity<CommonResponseObject> availabilityCalendar(
            HttpServletRequest request,
            @PathVariable String trainNo,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String date,
            @RequestParam(name = "class", required = false) String trainClass,
            @RequestParam(required = false, defaultValue = "GN") String quota) {
        checkRateLimit(request);
        String frm = SearchInputValidator.trim(from);
        String dest = SearchInputValidator.trim(to);
        String dateRaw = SearchInputValidator.trim(date);
        String cls = SearchInputValidator.trim(trainClass);
        SearchInputValidator.requireAll("trainNo, from, to, date, class", trainNo, frm, dest, dateRaw, cls);
        String quotaRaw = SearchInputValidator.trim(quota).isEmpty() ? SearchConstants.DEFAULT_QUOTA : quota;
        return ResponseEntity.ok(CommonResponseObject.success(calendarService.fetch(
                SearchInputValidator.trainNo(trainNo),
                SearchInputValidator.stationCode(frm, "from"),
                SearchInputValidator.stationCode(dest, "to"),
                SearchInputValidator.date(dateRaw),
                SearchInputValidator.trainClass(cls),
                SearchInputValidator.quota(quotaRaw))));
    }

    @Operation(summary = "Schedule of a train", description = "Station by station timetable. Optional query: journeyDate (default today).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Schedule"),
            @ApiResponse(responseCode = "400", description = "Invalid train number or date"),
            @ApiResponse(responseCode = "404", description = "Schedule not found"),
            @ApiResponse(responseCode = "429", description = "Rate limit exceeded"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")
    })
    @GetMapping("/{trainNo}/schedule")
    public ResponseEntity<CommonResponseObject> schedule(
            HttpServletRequest request,
            @PathVariable String trainNo,
            @RequestParam(required = false) String journeyDate) {
        checkRateLimit(request);
        return ResponseEntity.ok(CommonResponseObject.success(scheduleService.getSchedule(
                SearchInputValidator.trainNo(trainNo), SearchInputValidator.optionalDate(journeyDate))));
    }

    private void checkRateLimit(HttpServletRequest request) {
        if (!rateLimiter.allow(clientKey(request))) {
            throw new TrainException("Too many requests. Please try again later.", HttpStatus.TOO_MANY_REQUESTS);
        }
    }

    /** First address of {@code X-Forwarded-For}, else the remote address. Package-private for tests. */
    static String clientKey(HttpServletRequest request) {
        String forwardedFor = request.getHeader(SearchConstants.FORWARDED_FOR_HEADER);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String first = forwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return remote != null ? remote : "unknown";
    }
}
