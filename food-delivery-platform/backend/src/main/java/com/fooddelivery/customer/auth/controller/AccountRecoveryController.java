package com.fooddelivery.customer.auth.controller;

import com.fooddelivery.customer.auth.service.OtpService;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.customer.model.Customer;
import com.fooddelivery.customer.customer.repository.CustomerRepository;
import com.fooddelivery.customer.exception.BusinessException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AccountRecoveryController {
  private final CustomerRepository customers;
  private final OtpService otp;
  private final PasswordEncoder passwordEncoder;

  public AccountRecoveryController(
      CustomerRepository customers, OtpService otp, PasswordEncoder passwordEncoder) {
    this.customers = customers;
    this.otp = otp;
    this.passwordEncoder = passwordEncoder;
  }

  @PostMapping("/forgot-password")
  public ApiResponse<Void> forgot(@Valid @RequestBody DestinationRequest request) {
    find(request.destination());
    otp.issue(request.destination(), OtpService.Purpose.PASSWORD_RESET);
    return ApiResponse.success("If the account exists, a reset OTP has been sent", null);
  }

  @PostMapping("/otp/verify")
  public ApiResponse<VerificationResponse> verify(@Valid @RequestBody VerifyOtpRequest request) {
    String verificationToken = otp.verify(request.destination(), request.purpose(), request.otp());
    if (request.purpose() == OtpService.Purpose.EMAIL_VERIFICATION
        || request.purpose() == OtpService.Purpose.MOBILE_VERIFICATION) {
      Customer customer = find(request.destination());
      if (request.purpose() == OtpService.Purpose.EMAIL_VERIFICATION) {
        customer.setEmailVerified(true);
      } else {
        customer.setMobileVerified(true);
      }
      customers.save(customer);
    }
    return ApiResponse.success("OTP verified", new VerificationResponse(verificationToken));
  }

  @PostMapping("/otp/request")
  public ApiResponse<Void> requestVerification(@Valid @RequestBody VerificationRequest request) {
    if (request.purpose() == OtpService.Purpose.PASSWORD_RESET) {
      throw new BusinessException(
          "INVALID_OTP_PURPOSE", "Use forgot-password for password reset", HttpStatus.BAD_REQUEST);
    }
    Customer customer = find(request.destination());
    if (request.purpose() == OtpService.Purpose.EMAIL_VERIFICATION
        && !customer.getEmail().equalsIgnoreCase(request.destination())) {
      throw new BusinessException(
          "EMAIL_MISMATCH", "Email does not match account", HttpStatus.BAD_REQUEST);
    }
    if (request.purpose() == OtpService.Purpose.MOBILE_VERIFICATION
        && !customer.getMobile().equals(request.destination())) {
      throw new BusinessException(
          "MOBILE_MISMATCH", "Mobile does not match account", HttpStatus.BAD_REQUEST);
    }
    otp.issue(request.destination(), request.purpose());
    return ApiResponse.success("Verification OTP sent", null);
  }

  @PostMapping("/reset-password")
  public ApiResponse<Void> reset(@Valid @RequestBody ResetPasswordRequest request) {
    otp.consumeVerification(
        request.destination(), OtpService.Purpose.PASSWORD_RESET, request.verificationToken());
    Customer customer = find(request.destination());
    customer.setPassword(passwordEncoder.encode(request.newPassword()));
    customers.save(customer);
    return ApiResponse.success("Password reset successful", null);
  }

  private Customer find(String destination) {
    return (destination.contains("@")
            ? customers.findByEmailIgnoreCase(destination)
            : customers.findByMobile(destination))
        .orElseThrow(
            () ->
                new BusinessException(
                    "ACCOUNT_NOT_FOUND", "Account not found", HttpStatus.NOT_FOUND));
  }

  public record DestinationRequest(@NotBlank String destination) {}

  public record VerificationRequest(@NotBlank String destination, OtpService.Purpose purpose) {}

  public record VerifyOtpRequest(
      @NotBlank String destination,
      OtpService.Purpose purpose,
      @NotBlank @Size(min = 6, max = 6) String otp) {}

  public record VerificationResponse(String verificationToken) {}

  public record ResetPasswordRequest(
      @NotBlank String destination,
      @NotBlank String verificationToken,
      @NotBlank @Size(min = 8) String newPassword) {}
}
