package com.railcab.train.cancellation;

import com.railcab.train.cancellation.TrainCancellationUseCase.LifecycleOutput;
import com.railcab.train.cancellation.dto.CancelRequest;
import com.railcab.train.cancellation.dto.CancellationChargesRequest;
import com.railcab.train.cancellation.dto.ChangeBoardingPointRequest;
import com.railcab.train.cancellation.dto.FileTdrRequest;
import com.railcab.train.cancellation.dto.OptVikalpRequest;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Post-booking lifecycle endpoints of the caller's own bookings: cancellation charges, cancel, TDR,
 * boarding point, Vikalp and refund details. The caller is always taken from the token. An IRCTC call
 * whose outcome is unknown answers 202 ("we are confirming with IRCTC") instead of success or failure.
 */
@RestController
@RequestMapping("/api/v1/train/bookings")
@Tag(name = "Train cancellation", description = "Cancel, TDR, boarding point change and Vikalp for the caller's bookings.")
public class TrainCancellationController {

    private final TrainCancellationUseCase service;
    private final CommonRequestMapper requestMapper;

    /**
     * Creates the controller.
     *
     * @param service       the use case
     * @param requestMapper unwraps and validates request objects
     */
    public TrainCancellationController(TrainCancellationUseCase service, CommonRequestMapper requestMapper) {
        this.service = service;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "Cancellation charges",
            description = "Prices a cancellation for a live booking (bookingId or clientTransactionId plus psgnToken) or a "
                    + "pre-booking estimate (totalFare, journeyDate, departureTime, jClass). Request payload is a CancellationChargesRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Charges calculated"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @RequestObjectType(CancellationChargesRequest.class)
    @PostMapping("/cancellation-charges")
    public ResponseEntity<CommonResponseObject> cancellationCharges(@Valid @RequestBody CommonRequestObject commonRequest) {
        CancellationChargesRequest request = requestMapper.requireRequestObject(commonRequest, CancellationChargesRequest.class);
        return respond(service.cancellationCharges(new TrainCancellationUseCase.ChargesInput(CurrentUser.requireId(), request)));
    }

    @Operation(summary = "Cancel passengers",
            description = "Cancels the passengers flagged Y in psgnToken. Answers 202 when IRCTC has not confirmed yet. "
                    + "Retrying the same request never cancels twice. The refund is an explicit admin action. Request payload is a CancelRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Cancelled"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "422", description = "Rejected by IRCTC")})
    @RequestObjectType(CancelRequest.class)
    @PostMapping("/{id}/cancel")
    public ResponseEntity<CommonResponseObject> cancel(@Parameter(description = "Booking id") @PathVariable Long id,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        CancelRequest request = requestMapper.requireRequestObject(commonRequest, CancelRequest.class);
        return respond(service.cancel(new TrainCancellationUseCase.CancelInput(CurrentUser.requireId(), id, request)));
    }

    @Operation(summary = "File a TDR", description = "Files a TDR claim with IRCTC. Answers 202 when IRCTC has not confirmed yet. "
            + "Request payload is a FileTdrRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "TDR filed"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "422", description = "Rejected by IRCTC")})
    @RequestObjectType(FileTdrRequest.class)
    @PostMapping("/{id}/file-tdr")
    public ResponseEntity<CommonResponseObject> fileTdr(@Parameter(description = "Booking id") @PathVariable Long id,
                                                        @Valid @RequestBody CommonRequestObject commonRequest) {
        FileTdrRequest request = requestMapper.requireRequestObject(commonRequest, FileTdrRequest.class);
        return respond(service.fileTdr(new TrainCancellationUseCase.TdrInput(CurrentUser.requireId(), id, request)));
    }

    @Operation(summary = "Change boarding point", description = "Changes the boarding station of a booked ticket. "
            + "Request payload is a ChangeBoardingPointRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Changed"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @RequestObjectType(ChangeBoardingPointRequest.class)
    @PostMapping("/{id}/change-boarding-point")
    public ResponseEntity<CommonResponseObject> changeBoardingPoint(@Parameter(description = "Booking id") @PathVariable Long id,
                                                                    @Valid @RequestBody CommonRequestObject commonRequest) {
        ChangeBoardingPointRequest request = requestMapper.requireRequestObject(commonRequest, ChangeBoardingPointRequest.class);
        return respond(service.changeBoardingPoint(new TrainCancellationUseCase.BoardingInput(CurrentUser.requireId(), id, request)));
    }

    @Operation(summary = "Vikalp alternate trains", description = "Lists the alternate trains IRCTC offers under Vikalp.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "List returned"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @GetMapping("/{id}/vikalp-trains")
    public ResponseEntity<CommonResponseObject> vikalpTrains(@Parameter(description = "Booking id") @PathVariable Long id) {
        return respond(service.vikalpTrains(new TrainCancellationUseCase.BookingInput(CurrentUser.requireId(), id)));
    }

    @Operation(summary = "Opt for Vikalp", description = "Opts for alternate trains under Vikalp. Request payload is an OptVikalpRequest.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Opted"),
            @ApiResponse(responseCode = "202", description = "Being confirmed with IRCTC"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @RequestObjectType(OptVikalpRequest.class)
    @PostMapping("/{id}/opt-vikalp")
    public ResponseEntity<CommonResponseObject> optVikalp(@Parameter(description = "Booking id") @PathVariable Long id,
                                                          @Valid @RequestBody CommonRequestObject commonRequest) {
        OptVikalpRequest request = requestMapper.requireRequestObject(commonRequest, OptVikalpRequest.class);
        return respond(service.optVikalp(new TrainCancellationUseCase.OptVikalpInput(CurrentUser.requireId(), id, request)));
    }

    @Operation(summary = "TDR details", description = "Fetches TDR eligibility and reasons from IRCTC booking history.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Details returned"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @GetMapping("/{id}/tdr-details")
    public ResponseEntity<CommonResponseObject> tdrDetails(@Parameter(description = "Booking id") @PathVariable Long id,
                                                           @Parameter(description = "IRCTC current-status filter") @RequestParam(defaultValue = "T") String currentStatus) {
        return respond(service.tdrDetails(new TrainCancellationUseCase.TdrDetailsInput(CurrentUser.requireId(), id, currentStatus)));
    }

    @Operation(summary = "Refund details", description = "Fetches IRCTC's refund details for one cancellation of the booking.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Details returned"),
            @ApiResponse(responseCode = "404", description = "Booking not found")})
    @GetMapping("/{id}/refund-details")
    public ResponseEntity<CommonResponseObject> refundDetails(@Parameter(description = "Booking id") @PathVariable Long id,
                                                              @Parameter(description = "Zero-based cancellation index; negative counts from the last") @RequestParam(defaultValue = "-1") int cancellationIndex) {
        return respond(service.refundDetails(new TrainCancellationUseCase.RefundDetailsInput(CurrentUser.requireId(), id, cancellationIndex)));
    }

    /** 200 with the payload when IRCTC confirmed; 202 with the same envelope when it is still being confirmed. */
    private static ResponseEntity<CommonResponseObject> respond(LifecycleOutput out) {
        CommonResponseObject body = CommonResponseObject.success(out.message(), out.data());
        return out.confirmed() ? ResponseEntity.ok(body) : ResponseEntity.accepted().body(body);
    }
}
