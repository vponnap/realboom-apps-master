package com.matrimonial.api.controller.safety;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.ReportRequest;
import com.matrimonial.api.service.moderation.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    public ResponseEntity<Void> reportProfile(Authentication authentication, @Valid @RequestBody ReportRequest request) {
        reportService.reportProfile(authentication.getName(), request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
