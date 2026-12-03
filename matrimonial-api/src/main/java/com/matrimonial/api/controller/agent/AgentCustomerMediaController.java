package com.matrimonial.api.controller.agent;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.PhotoUploadResponse;
import com.matrimonial.api.dto.PreferenceRequest;
import com.matrimonial.api.dto.PreferenceResponse;
import com.matrimonial.api.service.agent.AgentCustomerMediaService;
import com.matrimonial.api.service.identity.CallerTenant;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * Photos, horoscope and partner preferences an agent adds to a customer's profile on their behalf. Which privilege allows each call is
 * in the gateway's catalogue; the customer must be one the caller may reach.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/agent/customers/{userId}")
@RequiredArgsConstructor
public class AgentCustomerMediaController {

    private final AgentCustomerMediaService service;

    @PostMapping(value = "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<PhotoUploadResponse> photo(Authentication authentication, @PathVariable String userId,
                                                     @RequestParam("file") MultipartFile file) {
        var uploaded = service.uploadPhoto(CallerTenant.of(authentication), userId, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(PhotoUploadResponse.builder()
                .photoId(uploaded.photoId()).possibleDuplicates(uploaded.possibleDuplicates()).build());
    }

    @PostMapping(value = "/horoscope", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, String>> horoscope(Authentication authentication, @PathVariable String userId,
                                                         @RequestParam("file") MultipartFile file) {
        String documentId = service.uploadHoroscope(CallerTenant.of(authentication), userId, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("documentId", documentId));
    }

    @PutMapping("/preference")
    public ResponseEntity<PreferenceResponse> preference(Authentication authentication, @PathVariable String userId,
                                                         @Valid @RequestBody PreferenceRequest request) {
        return ResponseEntity.ok(service.savePreferences(CallerTenant.of(authentication), userId, request));
    }
}
