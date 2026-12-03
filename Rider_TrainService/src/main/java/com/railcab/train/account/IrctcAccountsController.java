package com.railcab.train.account;

import com.railcab.train.account.dto.IrctcForgotRequest;
import com.railcab.train.account.dto.IrctcOtpSendRequest;
import com.railcab.train.account.dto.IrctcOtpVerifyRequest;
import com.railcab.train.account.dto.IrctcRegisterRequest;
import com.railcab.train.account.dto.LinkIrctcAccountRequest;
import com.railcab.train.account.dto.PatchIrctcAccountRequest;
import com.railcab.train.common.CommonRequestMapper;
import com.railcab.train.common.CommonRequestObject;
import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.common.RequestObjectType;
import com.railcab.train.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Thin HTTP layer for IRCTC account linking. The caller always comes from the token. */
@RestController
@RequestMapping("/api/v1/train/irctc-accounts")
@Tag(name = "IRCTC accounts", description = "Link IRCTC logins to the signed-in user (OTP-verified) and IRCTC registration helpers.")
public class IrctcAccountsController {

    private final IrctcAccountsServiceUseCase service;
    private final CommonRequestMapper requestMapper;

    /**
     * Creates the controller.
     *
     * @param service       use case
     * @param requestMapper request envelope mapper
     */
    public IrctcAccountsController(IrctcAccountsServiceUseCase service, CommonRequestMapper requestMapper) {
        this.service = service;
        this.requestMapper = requestMapper;
    }

    /** Checks whether an IRCTC id is valid and active. */
    @Operation(summary = "Validate an IRCTC user id", description = "Asks IRCTC whether the id is registered, verified and enabled.")
    @GetMapping("/validate")
    public ResponseEntity<CommonResponseObject> validate(
            @Parameter(description = "IRCTC user id") @RequestParam(name = "userId", required = false) String userId) {
        CurrentUser.requireId();
        return ResponseEntity.ok(CommonResponseObject.success(
                service.validate(new IrctcAccountsServiceUseCase.ValidateInput(userId)).result()));
    }

    /** Lists the caller's linked accounts. */
    @Operation(summary = "List linked IRCTC accounts", description = "The caller's active accounts, primary first.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> list() {
        return ResponseEntity.ok(CommonResponseObject.success(
                service.list(new IrctcAccountsServiceUseCase.ListInput(CurrentUser.requireId())).accounts()));
    }

    /** Links an IRCTC login after OTP verification. */
    @Operation(summary = "Link an IRCTC account",
            description = "Requires a successful otp/verify for the same IRCTC login in the last 15 minutes (403 otherwise). "
                    + "409 when the user already has an account or the login is linked elsewhere. Payload is a LinkIrctcAccountRequest.")
    @RequestObjectType(LinkIrctcAccountRequest.class)
    @PostMapping
    public ResponseEntity<CommonResponseObject> link(@Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        LinkIrctcAccountRequest request = requestMapper.requireRequestObject(commonRequest, LinkIrctcAccountRequest.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(
                "IRCTC account linked successfully",
                service.link(new IrctcAccountsServiceUseCase.LinkInput(userId, request)).account()));
    }

    /** Updates a linked account. */
    @Operation(summary = "Update a linked IRCTC account", description = "Set primary, or change the login (needs OTP proof). Payload is a PatchIrctcAccountRequest.")
    @RequestObjectType(PatchIrctcAccountRequest.class)
    @PatchMapping("/{id}")
    public ResponseEntity<CommonResponseObject> patch(@Parameter(description = "Account id") @PathVariable Long id,
                                                      @Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        PatchIrctcAccountRequest request = requestMapper.requireRequestObject(commonRequest, PatchIrctcAccountRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success("IRCTC account updated",
                service.patch(new IrctcAccountsServiceUseCase.PatchInput(userId, id, request)).account()));
    }

    /** Unlinks a linked account. */
    @Operation(summary = "Remove a linked IRCTC account", description = "Soft-deletes the caller's account; 404 if it is not theirs.")
    @DeleteMapping("/{id}")
    public ResponseEntity<CommonResponseObject> delete(@Parameter(description = "Account id") @PathVariable Long id) {
        String userId = CurrentUser.requireId();
        Long removed = service.delete(new IrctcAccountsServiceUseCase.DeleteInput(userId, id)).id();
        return ResponseEntity.ok(CommonResponseObject.success("IRCTC account removed", java.util.Map.of("id", removed)));
    }

    /** Registers a new IRCTC user. */
    @Operation(summary = "Register a new IRCTC user", description = "Payload is an IrctcRegisterRequest, forwarded to IRCTC.")
    @RequestObjectType(IrctcRegisterRequest.class)
    @PostMapping("/register")
    public ResponseEntity<CommonResponseObject> register(@Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        IrctcRegisterRequest request = requestMapper.requireRequestObject(commonRequest, IrctcRegisterRequest.class);
        return proxy(service.register(new IrctcAccountsServiceUseCase.RegisterInput(userId, request)));
    }

    /** PIN code details. */
    @Operation(summary = "IRCTC PIN details")
    @GetMapping("/pin/{pin}")
    public ResponseEntity<CommonResponseObject> pin(@PathVariable String pin,
                                                    @RequestParam(required = false) String city) {
        CurrentUser.requireId();
        return proxy(service.pinDetails(new IrctcAccountsServiceUseCase.PinInput(pin, city)));
    }

    /** Country list. */
    @Operation(summary = "IRCTC country list")
    @GetMapping("/country")
    public ResponseEntity<CommonResponseObject> country() {
        CurrentUser.requireId();
        return proxy(service.countryList());
    }

    /** Has IRCTC send its OTP. */
    @Operation(summary = "Send IRCTC OTP",
            description = "Asks IRCTC to send its OTP to the owner of the login. otpType: B (both), E (email), M (mobile). "
                    + "Max 5 per 10 minutes per user. Payload is an IrctcOtpSendRequest.")
    @RequestObjectType(IrctcOtpSendRequest.class)
    @PostMapping("/otp/send/{otpType}")
    public ResponseEntity<CommonResponseObject> otpSend(@PathVariable String otpType,
                                                        @Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        IrctcOtpSendRequest request = requestMapper.requireRequestObject(commonRequest, IrctcOtpSendRequest.class);
        return proxy(service.otpSend(
                new IrctcAccountsServiceUseCase.OtpSendInput(userId, otpType, request.irctcUserLogin())));
    }

    /** Verifies the OTP; on success the login can be linked. */
    @Operation(summary = "Verify IRCTC OTP",
            description = "Verifies the OTP(s) in the body. A success lets this user link that IRCTC login for 15 minutes. "
                    + "Max 5 per 10 minutes per user. Payload is an IrctcOtpVerifyRequest.")
    @RequestObjectType(IrctcOtpVerifyRequest.class)
    @PostMapping("/otp/verify/{otpType}")
    public ResponseEntity<CommonResponseObject> otpVerify(@PathVariable String otpType,
                                                          @Valid @RequestBody CommonRequestObject commonRequest) {
        String userId = CurrentUser.requireId();
        IrctcOtpVerifyRequest request = requestMapper.requireRequestObject(commonRequest, IrctcOtpVerifyRequest.class);
        return proxy(service.otpVerify(new IrctcAccountsServiceUseCase.OtpVerifyInput(userId, otpType, request)));
    }

    /** User availability check. */
    @Operation(summary = "Check IRCTC user availability")
    @GetMapping("/check-availability")
    public ResponseEntity<CommonResponseObject> checkAvailability(@RequestParam(required = false) String userid,
                                                                  @RequestParam(required = false) String email,
                                                                  @RequestParam(required = false) String mobile,
                                                                  @RequestParam(required = false) String userpan,
                                                                  @RequestParam(required = false) String agentpan,
                                                                  @RequestParam(required = false) String certid) {
        CurrentUser.requireId();
        return proxy(service.checkAvailability(
                new IrctcAccountsServiceUseCase.AvailabilityInput(userid, email, mobile, userpan, agentpan, certid)));
    }

    /** Forgot password / user details. */
    @Operation(summary = "IRCTC forgot password / details", description = "requestType: P (password) or U (user details). Payload is an IrctcForgotRequest.")
    @RequestObjectType(IrctcForgotRequest.class)
    @PostMapping("/forgot/{requestType}")
    public ResponseEntity<CommonResponseObject> forgot(@PathVariable String requestType,
                                                       @Valid @RequestBody CommonRequestObject commonRequest) {
        CurrentUser.requireId();
        IrctcForgotRequest request = requestMapper.requireRequestObject(commonRequest, IrctcForgotRequest.class);
        return proxy(service.forgot(new IrctcAccountsServiceUseCase.ForgotInput(requestType, request)));
    }

    private static ResponseEntity<CommonResponseObject> proxy(IrctcAccountsServiceUseCase.ProxyOutput output) {
        return ResponseEntity.ok(CommonResponseObject.success(output.message(), output.data()));
    }
}
