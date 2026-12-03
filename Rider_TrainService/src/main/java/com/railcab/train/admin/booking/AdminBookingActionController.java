package com.railcab.train.admin.booking;

import com.railcab.train.admin.booking.dto.AdminCancelBookingRequest;
import com.railcab.train.admin.booking.dto.AdminCancellationChargesRequest;
import com.railcab.train.admin.booking.dto.AdminFileTdrRequest;
import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.common.WebConstants;
import com.railcab.train.security.CurrentUser;
import com.railcab.train.ticket.TicketServiceUseCase.PdfOutput;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin actions on any customer's booking. Bodies use the same {@code {"requestObject": {...}}} envelope as the
 * customer endpoints. The caller (admin) is taken from the token; whether they may use each endpoint is decided
 * by the gateway privilege.
 */
@RestController
@RequestMapping("/api/v1/train/admin/bookings")
@Tag(name = "Admin train booking actions", description = "Cancel, fee preview, TDR and ticket PDF for any booking.")
public class AdminBookingActionController {

    private final AdminBookingActionUseCase actions;
    private final CommonRequestMapper requestMapper;

    /**
     * @param actions       the admin action use case
     * @param requestMapper unwraps and validates request objects
     */
    public AdminBookingActionController(AdminBookingActionUseCase actions, CommonRequestMapper requestMapper) {
        this.actions = actions;
        this.requestMapper = requestMapper;
    }

    /** Fee preview for a live booking. */
    @Operation(summary = "Preview cancellation charges of a booking",
            description = "Prices cancelling the passengers flagged Y in psgnToken. Read-only. Request payload is an AdminCancellationChargesRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Charges calculated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @RequestObjectType(AdminCancellationChargesRequest.class)
    @PostMapping("/{id}/cancellation-charges")
    public ResponseEntity<CommonResponseObject> cancellationCharges(@Parameter(description = "Booking id") @PathVariable Long id,
                                                                    @Valid @RequestBody CommonRequestObject commonRequest) {
        AdminCancellationChargesRequest request =
                requestMapper.requireRequestObject(commonRequest, AdminCancellationChargesRequest.class);
        return respond(actions.cancellationCharges(id, request));
    }

    /** Cancels on the customer's behalf. */
    @Operation(summary = "Cancel a booking on behalf of the customer",
            description = "Same flow as the customer cancel, without the owner check. Answers 202 when IRCTC has not confirmed yet. "
                    + "Retrying the same request never cancels twice. The refund stays an explicit admin action. "
                    + "The acting admin and the reason are recorded. Request payload is an AdminCancelBookingRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Cancelled"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "422", description = "Rejected by IRCTC")})
    @RequestObjectType(AdminCancelBookingRequest.class)
    @PostMapping("/{id}/cancel")
    public ResponseEntity<CommonResponseObject> cancel(@Parameter(description = "Booking id") @PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        AdminCancelBookingRequest request = requestMapper.requireRequestObject(commonRequest, AdminCancelBookingRequest.class);
        return respond(actions.cancel(id, CurrentUser.requireId(), request));
    }

    /** Files a TDR on the customer's behalf. */
    @Operation(summary = "File a TDR on behalf of the customer",
            description = "Same flow as the customer TDR filing, without the owner check. Answers 202 when IRCTC has not confirmed yet. "
                    + "The acting admin and the reason are recorded. Request payload is an AdminFileTdrRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "TDR filed"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "422", description = "Rejected by IRCTC")})
    @RequestObjectType(AdminFileTdrRequest.class)
    @PostMapping("/{id}/file-tdr")
    public ResponseEntity<CommonResponseObject> fileTdr(@Parameter(description = "Booking id") @PathVariable Long id,
                                                        @Valid @RequestBody CommonRequestObject commonRequest) {
        AdminFileTdrRequest request = requestMapper.requireRequestObject(commonRequest, AdminFileTdrRequest.class);
        return respond(actions.fileTdr(id, CurrentUser.requireId(), request));
    }

    /** Ticket PDF of any booking. */
    @Operation(summary = "Download the ticket PDF of any booking",
            description = "Not owner-scoped. 404 when unknown; 422 unless the booking is ticketed (confirmed with a PNR).")
    @GetMapping(value = "/{id}/ticket.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> ticketPdf(@Parameter(description = "Booking id") @PathVariable Long id) {
        PdfOutput pdf = actions.ticketPdf(id);
        String safePnr = pdf.pnr().replaceAll("[^A-Za-z0-9]", "");
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(WebConstants.ERS_FILE_PREFIX + safePnr + WebConstants.PDF_EXTENSION).build().toString())
                .cacheControl(CacheControl.noStore().mustRevalidate())
                .header(HttpHeaders.PRAGMA, WebConstants.NO_CACHE)
                .header(WebConstants.X_CONTENT_TYPE_OPTIONS, WebConstants.NOSNIFF)
                .contentLength(pdf.bytes().length)
                .body(pdf.bytes());
    }

    /** 200 with the payload when IRCTC confirmed; 202 with the same envelope when it is still being confirmed. */
    private static ResponseEntity<CommonResponseObject> respond(LifecycleOutput out) {
        CommonResponseObject body = CommonResponseObject.success(out.message(), out.data());
        return out.confirmed() ? ResponseEntity.ok(body) : ResponseEntity.accepted().body(body);
    }
}
