package com.matrimonial.api.controller.payment;

import com.matrimonial.api.config.ApiPaths;
import com.matrimonial.api.dto.PaymentTransactionResponse;
import com.matrimonial.api.service.payment.MyPaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** A member's own payment receipts. Buying and fulfilling are on the credit and subscription controllers. */
@RestController
@RequiredArgsConstructor
public class PaymentController {

    private final MyPaymentService myPaymentService;

    @GetMapping(ApiPaths.BASE + "/payments/me")
    public ResponseEntity<Page<PaymentTransactionResponse>> myPayments(Authentication authentication,
                                                                       @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(myPaymentService.list(authentication.getName(), pageable));
    }

    @GetMapping(ApiPaths.BASE + "/payments/{transactionId}")
    public ResponseEntity<PaymentTransactionResponse> payment(Authentication authentication, @PathVariable String transactionId) {
        return ResponseEntity.ok(myPaymentService.get(authentication.getName(), transactionId));
    }
}
