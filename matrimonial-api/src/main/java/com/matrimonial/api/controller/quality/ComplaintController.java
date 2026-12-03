package com.matrimonial.api.controller.quality;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.ComplaintResponse;
import com.matrimonial.api.dto.FileComplaintRequest;
import com.matrimonial.api.service.identity.CallerTenant;
import com.matrimonial.api.service.quality.ComplaintService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** A customer files a complaint about their agent and follows what became of it. */
@RestController
@RequestMapping(ApiPaths.BASE + "/complaints")
@RequiredArgsConstructor
public class ComplaintController {

    private final ComplaintService service;

    @PostMapping
    public ResponseEntity<ComplaintResponse> file(Authentication authentication, @Valid @RequestBody FileComplaintRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ComplaintResponse.forCustomer(service.file(CallerTenant.of(authentication), authentication.getName(), request)));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<ComplaintResponse>> mine(Authentication authentication) {
        return ResponseEntity.ok(service.mine(authentication.getName()));
    }
}
