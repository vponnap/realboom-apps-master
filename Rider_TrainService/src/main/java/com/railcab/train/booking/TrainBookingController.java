package com.railcab.train.booking;

import com.railcab.train.booking.dto.AadhaarOtpGenerateRequest;
import com.railcab.train.booking.dto.AadhaarOtpVerifyRequest;
import com.railcab.train.booking.dto.TrainBookingFareRequest;
import com.railcab.train.booking.dto.TrainBookingPaymentVerifyRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated booking endpoints. The caller is always {@link CurrentUser#requireId()}; a booking that
 * belongs to someone else is reported as 404. Cancellation, TDR and ticket PDF endpoints live elsewhere.
 */
@RestController
@RequestMapping("/api/v1/train/bookings")
@Tag(name = "Train bookings", description = "Fare validation, booking initiation, payment verification, IRCTC web view link and the user's tickets.")
public class TrainBookingController {

    private final TrainBookingUseCase bookingService;
    private final AadhaarOtpUseCase aadhaarOtpService;
    private final CommonRequestMapper requestMapper;

    /**
     * @param bookingService    booking use case
     * @param aadhaarOtpService Aadhaar OTP use case
     * @param requestMapper     envelope unpacker
     */
    public TrainBookingController(TrainBookingUseCase bookingService, AadhaarOtpUseCase aadhaarOtpService,
                                  CommonRequestMapper requestMapper) {
        this.bookingService = bookingService;
        this.aadhaarOtpService = aadhaarOtpService;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "Send an Aadhaar OTP", description = "Asks IRCTC to send an OTP. Requires aadhaarConsent=true. Payload is AadhaarOtpGenerateRequest.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP requested"),
            @ApiResponse(responseCode = "400", description = "Consent missing or IRCTC rejected the request"),
            @ApiResponse(responseCode = "502", description = "IRCTC unavailable")
    })
    @RequestObjectType(AadhaarOtpGenerateRequest.class)
    @PostMapping("/aadhaar-otp/generate")
    public ResponseEntity<CommonResponseObject> generateAadhaarOtp(@Valid @RequestBody CommonRequestObject commonRequest) {
        CurrentUser.requireId();
        AadhaarOtpGenerateRequest request = requestMapper.requireRequestObject(commonRequest, AadhaarOtpGenerateRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(
                aadhaarOtpService.generate(new AadhaarOtpUseCase.GenerateInput(request)).response()));
    }

    @Operation(summary = "Verify an Aadhaar OTP", description = "Verifies the OTP with IRCTC. Requires aadhaarConsent=true. Payload is AadhaarOtpVerifyRequest.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OTP verified"),
            @ApiResponse(responseCode = "400", description = "Validation failed or OTP rejected"),
            @ApiResponse(responseCode = "502", description = "IRCTC unavailable")
    })
    @RequestObjectType(AadhaarOtpVerifyRequest.class)
    @PostMapping("/aadhaar-otp/verify")
    public ResponseEntity<CommonResponseObject> verifyAadhaarOtp(@Valid @RequestBody CommonRequestObject commonRequest) {
        CurrentUser.requireId();
        AadhaarOtpVerifyRequest request = requestMapper.requireRequestObject(commonRequest, AadhaarOtpVerifyRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success("OTP verified successfully",
                aadhaarOtpService.verify(new AadhaarOtpUseCase.VerifyInput(request)).response()));
    }

    @Operation(summary = "Validate a fare", description = "Quotes the full payable amount for a journey using the caller's linked IRCTC account. Payload is TrainBookingFareRequest.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Fare quoted"),
            @ApiResponse(responseCode = "400", description = "Validation failed or no IRCTC account linked"),
            @ApiResponse(responseCode = "422", description = "IRCTC rejected the enquiry"),
            @ApiResponse(responseCode = "502", description = "IRCTC unavailable")
    })
    @RequestObjectType(TrainBookingFareRequest.class)
    @PostMapping("/validate-fare")
    public ResponseEntity<CommonResponseObject> validateFare(@Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        TrainBookingFareRequest request = requestMapper.requireRequestObject(commonRequest, TrainBookingFareRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(
                bookingService.validateFare(new TrainBookingUseCase.ValidateFareInput(userId, request)).fare()));
    }

    @Operation(summary = "Initiate a booking", description = "Creates the booking and its payment order. Idempotent per clientTransactionId; amounts are computed server-side. Payload is TrainBookingFareRequest.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Booking created or resumed"),
            @ApiResponse(responseCode = "400", description = "Validation failed or no IRCTC account linked"),
            @ApiResponse(responseCode = "409", description = "clientTransactionId belongs to another user"),
            @ApiResponse(responseCode = "502", description = "IRCTC or the payment provider is unavailable; retry initiate")
    })
    @RequestObjectType(TrainBookingFareRequest.class)
    @PostMapping("/initiate")
    public ResponseEntity<CommonResponseObject> initiate(@Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        TrainBookingFareRequest request = requestMapper.requireRequestObject(commonRequest, TrainBookingFareRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(
                bookingService.initiate(new TrainBookingUseCase.InitiateInput(userId, request)).booking()));
    }

    @Operation(summary = "Verify a booking's payment", description = "Confirms the Razorpay payment against the stored order and marks the booking PAID. Payload is TrainBookingPaymentVerifyRequest.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment recorded"),
            @ApiResponse(responseCode = "400", description = "Signature, order, amount or currency mismatch"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "409", description = "Payment not captured, already recorded or already used")
    })
    @RequestObjectType(TrainBookingPaymentVerifyRequest.class)
    @PostMapping("/{id}/payment/verify")
    public ResponseEntity<CommonResponseObject> verifyPayment(@Parameter(description = "Booking id or client transaction id") @PathVariable String id,
                                                              @Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        TrainBookingPaymentVerifyRequest request = requestMapper.requireRequestObject(commonRequest, TrainBookingPaymentVerifyRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success("Payment recorded",
                bookingService.verifyPayment(new TrainBookingUseCase.VerifyPaymentInput(userId, id, request)).result()));
    }

    @Operation(summary = "List the caller's bookings", description = "Tabs: upcoming (default), past, canceled. Zero-based page, size 1-50.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Bookings listed")})
    @GetMapping
    public ResponseEntity<CommonResponseObject> list(@RequestParam(defaultValue = "upcoming") String tab,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        String userId = CurrentUser.requireId();
        return ResponseEntity.ok(CommonResponseObject.success(
                bookingService.list(new TrainBookingUseCase.ListInput(userId, tab, page, size)).bookings()));
    }

    @Operation(summary = "Get one of the caller's bookings")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Booking found"),
            @ApiResponse(responseCode = "404", description = "Booking not found")
    })
    @GetMapping("/{id}")
    public ResponseEntity<CommonResponseObject> detail(@Parameter(description = "Booking id or client transaction id") @PathVariable String id) {
        String userId = CurrentUser.requireId();
        return ResponseEntity.ok(CommonResponseObject.success(
                bookingService.detail(new TrainBookingUseCase.DetailInput(userId, id)).booking()));
    }

    @Operation(summary = "Get the signed IRCTC web view link", description = "Only for a PAID booking that has no ticket yet. The link is public but signed and single-use.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Link returned"),
            @ApiResponse(responseCode = "404", description = "Booking not found"),
            @ApiResponse(responseCode = "409", description = "Not paid, already ticketed or link already used")
    })
    @GetMapping("/{id}/webview-link")
    public ResponseEntity<CommonResponseObject> webviewLink(@Parameter(description = "Booking id or client transaction id") @PathVariable String id) {
        String userId = CurrentUser.requireId();
        return ResponseEntity.status(HttpStatus.OK).body(CommonResponseObject.success(
                bookingService.webviewLink(new TrainBookingUseCase.WebviewLinkInput(userId, id)).link()));
    }
}
