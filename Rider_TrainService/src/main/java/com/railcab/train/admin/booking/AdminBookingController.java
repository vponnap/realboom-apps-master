package com.railcab.train.admin.booking;

import com.railcab.train.admin.CsvWriter;
import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Admin booking list, detail and CSV export. */
@RestController
@RequestMapping("/api/v1/train/admin/bookings")
@Tag(name = "Admin train bookings", description = "Admin view of train bookings.")
public class AdminBookingController {

    private final AdminBookingUseCase bookings;

    /** @param bookings the booking use case */
    public AdminBookingController(AdminBookingUseCase bookings) {
        this.bookings = bookings;
    }

    /** Paged booking list with filters and tab counts. */
    @Operation(summary = "List train bookings", description = "Server-side paged list; page is one-based. Optional filters: status (All, Confirmed, Pending, Failed, Cancelled), travelClass (for example 3A), paymentStatus (All, Paid, Failed, Refunded, Pending), query, fromDate, toDate.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer pageSize,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String query,
                                                     @RequestParam(required = false) String fromDate,
                                                     @RequestParam(required = false) String toDate,
                                                     @RequestParam(required = false) String travelClass,
                                                     @RequestParam(required = false) String paymentStatus) {
        return ResponseEntity.ok(CommonResponseObject.success(bookings.list(
                new AdminBookingUseCase.ListInput(page, pageSize, status, query, fromDate, toDate, travelClass,
                        paymentStatus))));
    }

    /** CSV export of the filtered bookings (at most 50,000 rows). */
    @Operation(summary = "Export train bookings as CSV",
            description = "Returns a CSV; text cells that could be read as formulas are neutralised.")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String query,
                                                        @RequestParam(required = false) String fromDate,
                                                        @RequestParam(required = false) String toDate,
                                                        @RequestParam(required = false) String travelClass,
                                                        @RequestParam(required = false) String paymentStatus) {
        AdminBookingUseCase.ExportOutput table = bookings.export(
                new AdminBookingUseCase.ExportInput(status, query, fromDate, toDate, travelClass, paymentStatus));
        // Built in memory (bounded by the row cap) instead of streamed: an async dispatch would lose the
        // stateless security context.
        byte[] body = CsvWriter.toBytes(table.headers(), table.rows());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bookings-" + LocalDate.now() + ".csv\"")
                .body(body);
    }

    /** Booking detail. */
    @Operation(summary = "Get a train booking")
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> detail(@PathVariable Long id) {
        return ResponseEntity.ok(CommonResponseObject.success(bookings.detail(id)));
    }
}
