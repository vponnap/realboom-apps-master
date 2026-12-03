package com.matrimonial.api.controller.account;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.AccountSelfResponse;
import com.matrimonial.api.dto.DataExportResponse;
import com.matrimonial.api.dto.NotificationPreferenceRequest;
import com.matrimonial.api.dto.NotificationPreferenceResponse;
import com.matrimonial.api.dto.SendPhoneOtpRequest;
import com.matrimonial.api.dto.VerifyPhoneOtpRequest;
import com.matrimonial.api.dto.UpdateLanguageRequest;
import com.matrimonial.api.service.account.AccountService;
import com.matrimonial.api.service.account.DataExportService;
import com.matrimonial.api.service.account.NotificationPreferenceService;
import com.matrimonial.api.service.account.PhoneVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A member's own matrimony account - see AccountService. Sign-in, passwords and sessions are Rider_UAM's. */
@RestController
@RequestMapping(ApiPaths.BASE + "/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;
    private final DataExportService dataExportService;
    private final PhoneVerificationService phoneVerificationService;
    private final NotificationPreferenceService notificationPreferenceService;

    @GetMapping("/me")
    public ResponseEntity<AccountSelfResponse> me(Authentication authentication) {
        return ResponseEntity.ok(accountService.getSelf(authentication.getName()));
    }

    /** Everything this application holds about the caller. */
    @GetMapping("/export")
    public ResponseEntity<DataExportResponse> export(Authentication authentication) {
        return ResponseEntity.ok(dataExportService.export(authentication.getName()));
    }

    /** Texts a six-digit code to the number; it becomes the account's verified number once the code is sent back. */
    @PostMapping("/phone/send-otp")
    public ResponseEntity<Void> sendPhoneOtp(Authentication authentication, @Valid @RequestBody SendPhoneOtpRequest request) {
        phoneVerificationService.sendOtp(authentication.getName(), request.getPhoneNumber());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/phone/verify")
    public ResponseEntity<Void> verifyPhone(Authentication authentication, @Valid @RequestBody VerifyPhoneOtpRequest request) {
        phoneVerificationService.verifyOtp(authentication.getName(), request.getCode());
        return ResponseEntity.noContent().build();
    }

    /** How the member wants to be told about each kind of event; everything on push until they change it. */
    @GetMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferenceResponse> notificationPreferences(Authentication authentication) {
        return ResponseEntity.ok(notificationPreferenceService.get(authentication.getName()));
    }

    @PutMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferenceResponse> updateNotificationPreferences(
            Authentication authentication, @Valid @RequestBody NotificationPreferenceRequest request) {
        return ResponseEntity.ok(notificationPreferenceService.update(authentication.getName(), request));
    }

    @PutMapping("/language")
    public ResponseEntity<Void> updateLanguage(Authentication authentication, @Valid @RequestBody UpdateLanguageRequest request) {
        accountService.updateLanguage(authentication.getName(), request.getPreferredLanguage());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/deactivate")
    public ResponseEntity<Void> deactivate(Authentication authentication) {
        accountService.deactivate(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(Authentication authentication) {
        accountService.logoutAllDevices(authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteAccount(Authentication authentication) {
        accountService.deleteAccount(authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
