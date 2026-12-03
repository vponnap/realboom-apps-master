package com.matrimonial.api.controller.ops.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.exception.CreditPacksDiscontinuedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Retired ops management of matrimony credit packs: credits are managed in the RealBoom wallet (Rider_WalletService
 * admin screens). The endpoints stay, still OPS-only, and always answer 410 CREDIT_PACKS_DISCONTINUED.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/ops/credit-packs")
public class OpsCreditPackController {

    @GetMapping
    public ResponseEntity<Void> listAll() {
        throw new CreditPacksDiscontinuedException();
    }

    @PostMapping
    public ResponseEntity<Void> create() {
        throw new CreditPacksDiscontinuedException();
    }

    @PostMapping("/{id}/deactivate")
    public ResponseEntity<Void> deactivate(@PathVariable String id) {
        throw new CreditPacksDiscontinuedException();
    }
}
