package com.matrimonial.api.controller.settings;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.SecurityPolicyRequest;
import com.matrimonial.api.dto.SecurityPolicyResponse;
import com.matrimonial.api.service.config.SecurityPolicyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(ApiPaths.BASE + "/ops/security-policy")
@RequiredArgsConstructor
public class SecurityPolicyController {

    private final SecurityPolicyService securityPolicyService;

    @GetMapping
    public ResponseEntity<SecurityPolicyResponse> getPolicy() {
        return ResponseEntity.ok(securityPolicyService.getPolicy());
    }

    @PutMapping
    public ResponseEntity<SecurityPolicyResponse> updatePolicy(Authentication authentication,
                                                                @Valid @RequestBody SecurityPolicyRequest request) {
        return ResponseEntity.ok(securityPolicyService.updatePolicy(request, authentication.getName()));
    }
}
