package com.matrimonial.api.controller.ops.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.WalletReplayRequest;
import com.matrimonial.api.dto.WalletReplayResponse;
import com.matrimonial.api.service.wallet.WalletReplayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin-only replay of wallet postings that never happened (see docs/WALLET_REPLAY_RUNBOOK.md). Dry run unless the body
 * says {@code "dryRun": false}. Gateway privilege MATRIMONY_WALLET_REPLAY_CREATE.
 */
@RestController
@RequestMapping(ApiPaths.BASE + "/ops/wallet-replay")
@RequiredArgsConstructor
public class OpsWalletReplayController {

    private final WalletReplayService walletReplayService;

    @PostMapping
    public ResponseEntity<WalletReplayResponse> replay(Authentication authentication,
                                                        @Valid @RequestBody WalletReplayRequest request) {
        return ResponseEntity.ok(walletReplayService.replay(authentication.getName(), request));
    }
}
