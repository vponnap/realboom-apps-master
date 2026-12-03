package com.rider.dispatchservice.driver.controller;

import com.rider.dispatchservice.dispatch.service.DriverAcceptanceRateService;
import com.rider.dispatchservice.driver.DriverConstants;
import com.rider.dispatchservice.driver.dto.AcceptanceRateResponse;
import com.rider.dispatchservice.driver.dto.DriverDocumentResponse;
import com.rider.dispatchservice.driver.dto.DriverResponse;
import com.rider.dispatchservice.driver.dto.UpdateDriverStatusRequest;
import com.rider.dispatchservice.driver.dto.UpsertDriverRequest;
import com.rider.dispatchservice.driver.model.DriverDocumentType;
import com.rider.dispatchservice.driver.service.DriverDocumentService;
import com.rider.dispatchservice.driver.service.DriverProfileService;
import com.rider.dispatchservice.driver.service.DriverStatusChangeService;
import com.rider.dispatchservice.shared.dto.ResponseObject;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping(DriverConstants.DRIVERS_API_PATH)
@RequiredArgsConstructor
public class DriverController {

    private final DriverProfileService driverProfileService;
    private final DriverAcceptanceRateService acceptanceRateService;
    private final DriverDocumentService driverDocumentService;
    private final DriverStatusChangeService driverStatusChangeService;

    @PostMapping
    public ResponseEntity<ResponseObject> create(@Valid @RequestBody UpsertDriverRequest request) {
        DriverResponse driver = driverProfileService.create(request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(driver).build());
    }

    @PutMapping("/{driverId}")
    public ResponseEntity<ResponseObject> update(@PathVariable String driverId,
                                                  @Valid @RequestBody UpsertDriverRequest request) {
        DriverResponse driver = driverProfileService.update(driverId, request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(driver).build());
    }

    @GetMapping("/{driverId}")
    public ResponseEntity<ResponseObject> get(@PathVariable String driverId) {
        DriverResponse driver = driverProfileService.get(driverId);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(driver).build());
    }

    @PostMapping("/{driverId}/status")
    public ResponseEntity<ResponseObject> updateStatus(@PathVariable String driverId,
                                                         @Valid @RequestBody UpdateDriverStatusRequest request) {
        DriverResponse driver = driverStatusChangeService.change(driverId, request.getStatus());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(driver).build());
    }

    @GetMapping("/{driverId}/acceptance-rate")
    public ResponseEntity<ResponseObject> acceptanceRate(@PathVariable String driverId) {
        double rate = acceptanceRateService.getRate(driverId);
        AcceptanceRateResponse response = AcceptanceRateResponse.builder()
                .driverId(driverId).acceptanceRate(rate).build();
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }

    /**
     * Uploads a driver KYC document (license, RC, insurance, or profile photo) to DMS
     * (Rider_DMS, port 9104) via {@link DriverDocumentService}/DmsServiceClient. A DMS
     * failure is surfaced to the caller as HTTP 502 rather than swallowed — see
     * DmsIntegrationException's javadoc for why an upload failure must not look like
     * success to the mobile app that's waiting on it.
     */
    @PostMapping(value = "/{driverId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResponseObject> uploadDocument(
            @PathVariable String driverId,
            @RequestParam("documentType") DriverDocumentType documentType,
            @RequestParam("file") MultipartFile file) {
        DriverDocumentResponse document = driverDocumentService.upload(driverId, documentType, file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.builder().status(true).object(document).build());
    }

    /**
     * Lists every KYC document on file for a driver across all {@link DriverDocumentType}
     * categories, delegating to DMS via {@link DriverDocumentService}.
     */
    @GetMapping("/{driverId}/documents")
    public ResponseEntity<ResponseObject> listDocuments(@PathVariable String driverId) {
        List<DriverDocumentResponse> documents = driverDocumentService.list(driverId);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(documents).build());
    }
}
