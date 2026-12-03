package com.matrimonial.api.controller.interest;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.dto.InterestResponse;
import com.matrimonial.api.dto.SendInterestRequest;
import com.matrimonial.api.service.interest.InterestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/interests")
@RequiredArgsConstructor
public class InterestController {

    private final InterestService interestService;

    @PostMapping
    public ResponseEntity<InterestResponse> sendInterest(Authentication authentication,
                                                           @Valid @RequestBody SendInterestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(interestService.sendInterest(authentication.getName(), request));
    }

    @PostMapping("/{interestId}/accept")
    public ResponseEntity<InterestResponse> accept(Authentication authentication, @PathVariable String interestId) {
        return ResponseEntity.ok(interestService.acceptInterest(authentication.getName(), interestId));
    }

    @PostMapping("/{interestId}/decline")
    public ResponseEntity<InterestResponse> decline(Authentication authentication, @PathVariable String interestId) {
        return ResponseEntity.ok(interestService.declineInterest(authentication.getName(), interestId));
    }

    @DeleteMapping("/{interestId}")
    public ResponseEntity<Void> withdraw(Authentication authentication, @PathVariable String interestId) {
        interestService.withdrawInterest(authentication.getName(), interestId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/received")
    public ResponseEntity<Page<InterestResponse>> listReceived(Authentication authentication,
                                                                 @RequestParam(required = false) DomainEnums.InterestStatus status,
                                                                 @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(interestService.listReceivedPage(authentication.getName(), status, pageable));
    }

    @GetMapping("/sent")
    public ResponseEntity<Page<InterestResponse>> listSent(Authentication authentication,
                                                             @RequestParam(required = false) DomainEnums.InterestStatus status,
                                                             @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(interestService.listSentPage(authentication.getName(), status, pageable));
    }

    @GetMapping("/with/{profileId}")
    public ResponseEntity<InterestResponse> getInterestWith(Authentication authentication, @PathVariable String profileId) {
        return interestService.getInterestWith(authentication.getName(), profileId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}
