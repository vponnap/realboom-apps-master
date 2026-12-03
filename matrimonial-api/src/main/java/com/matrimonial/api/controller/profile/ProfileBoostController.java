package com.matrimonial.api.controller.profile;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.ProfileBoostResponse;
import com.matrimonial.api.service.payment.ProfileBoostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ProfileBoostController {

    private final ProfileBoostService profileBoostService;

    @PostMapping(ApiPaths.BASE + "/profile-boosts/activate")
    public ResponseEntity<ProfileBoostResponse> activate(Authentication authentication) {
        return ResponseEntity.ok(profileBoostService.activate(authentication.getName()));
    }
}
