package com.rider.admin.finance.controller;

import com.rider.admin.finance.service.FinanceService;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.enums.DisputeStatus;
import com.rider.admin.shared.security.AuthContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class FinanceController {

    private final FinanceService financeService;

    @GetMapping("/finance/overview")
    public ResponseEntity<ResponseObject> overview(@RequestParam(required = false) String month) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getOverview(month)));
    }

    @GetMapping("/gst-report")
    public ResponseEntity<ResponseObject> gstReport(@RequestParam(required = false) String month) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getGstReport(month)));
    }

    @GetMapping("/earnings/driver/{driverId}")
    public ResponseEntity<ResponseObject> driverEarnings(@PathVariable String driverId) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getDriverEarnings(driverId)));
    }

    @GetMapping("/earnings/vendor/{vendorId}")
    public ResponseEntity<ResponseObject> vendorEarnings(@PathVariable String vendorId) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getVendorEarnings(vendorId)));
    }

    @PostMapping("/payouts/initiate")
    public ResponseEntity<ResponseObject> initiatePayout(@RequestBody Map<String, String> body,
                                                          @AuthenticationPrincipal AuthContext auth) {
        String payoutType = body.getOrDefault("payoutType", body.get("payout_type"));
        return ResponseEntity.ok(ResponseObject.success(
                financeService.initiatePayout(payoutType, body.get("mode"), auth)));
    }

    @GetMapping("/payouts")
    public ResponseEntity<ResponseObject> listPayouts(@RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getPayouts(page, size)));
    }

    @GetMapping("/payouts/{batchId}")
    public ResponseEntity<ResponseObject> getPayoutBatch(@PathVariable String batchId) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getPayoutById(batchId)));
    }

    @GetMapping("/disputes")
    public ResponseEntity<ResponseObject> listDisputes(@RequestParam(required = false) DisputeStatus status,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getDisputes(status, page, size)));
    }

    @PostMapping("/disputes/{id}/resolve")
    public ResponseEntity<ResponseObject> resolveDispute(@PathVariable String id,
                                                          @RequestBody Map<String, String> body,
                                                          @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(financeService.resolveDispute(id, body.get("notes"), auth)));
    }

    @GetMapping("/invoices")
    public ResponseEntity<ResponseObject> listInvoices(@RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getInvoices(page, size)));
    }

    @GetMapping("/invoices/{id}")
    public ResponseEntity<ResponseObject> getInvoice(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.success(financeService.getInvoiceById(id)));
    }

    @PostMapping("/invoices/generate")
    public ResponseEntity<ResponseObject> generateInvoice(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ResponseObject.success(Map.of("invoice_id", "draft-" + System.currentTimeMillis())));
    }

    @GetMapping("/invoices/{id}/pdf")
    public ResponseEntity<byte[]> invoicePdf(@PathVariable String id) {
        byte[] body = ("Invoice " + id).getBytes();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=invoice-" + id + ".txt")
                .contentType(MediaType.TEXT_PLAIN)
                .body(body);
    }
}
