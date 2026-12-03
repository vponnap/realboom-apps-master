package com.matrimonial.api.controller.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.exception.CreditPacksDiscontinuedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Retired matrimony credit packs and counters. Credits are bought, held and spent in the RealBoom wallet
 * (Rider_WalletService); these endpoints stay (so the privilege catalog and old clients get a clear answer) and
 * always answer 410 CREDIT_PACKS_DISCONTINUED.
 */
@RestController
public class CreditController {

    @GetMapping(ApiPaths.BASE + "/credit-packs")
    public ResponseEntity<Void> listAvailablePacks() {
        throw new CreditPacksDiscontinuedException();
    }

    @PostMapping(ApiPaths.BASE + "/credits/purchase/{packId}")
    public ResponseEntity<Void> purchase(@PathVariable String packId) {
        throw new CreditPacksDiscontinuedException();
    }

    @PostMapping(ApiPaths.BASE + "/credits/confirm/{transactionId}")
    public ResponseEntity<Void> confirm(@PathVariable String transactionId) {
        throw new CreditPacksDiscontinuedException();
    }

    @GetMapping(ApiPaths.BASE + "/credits/me")
    public ResponseEntity<Void> getMyBalances() {
        throw new CreditPacksDiscontinuedException();
    }
}
