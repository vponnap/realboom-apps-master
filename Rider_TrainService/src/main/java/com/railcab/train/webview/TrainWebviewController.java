package com.railcab.train.webview;

import com.railcab.train.webview.TrainWebviewUseCase.PageOutput;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public (no bearer token) endpoints of the IRCTC hand-off. Access is controlled by the {@code sig}
 * query parameter, an HMAC over the booking id, its one-time nonce and the purpose of the link.
 */
@RestController
@RequestMapping("/api/v1/train/public/bookings")
@Tag(name = "Train web view", description = "Signed public endpoints used by the in-app browser and by IRCTC.")
public class TrainWebviewController {

    private final TrainWebviewUseCase webviewService;

    /**
     * @param webviewService web view use case
     */
    public TrainWebviewController(TrainWebviewUseCase webviewService) {
        this.webviewService = webviewService;
    }

    @Operation(summary = "IRCTC web view hand-off page", description = "HTML page that auto-posts the paid booking to the IRCTC web view login. Requires the signed link from GET /bookings/{id}/webview-link.")
    @GetMapping(value = "/{clientTxnId}/webview", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> webview(@PathVariable String clientTxnId,
                                          @RequestParam(required = false) String sig) {
        return toResponse(webviewService.renderWebview(new TrainWebviewUseCase.WebviewInput(clientTxnId, sig)));
    }

    @Operation(summary = "IRCTC return callback", description = "Called by IRCTC (form-encoded) when ticketing finishes. The posted body is ignored; the outcome is confirmed with IRCTC. The link works once.")
    @PostMapping("/{clientTxnId}/return")
    public ResponseEntity<String> bookingReturn(@PathVariable String clientTxnId,
                                                @RequestParam(required = false) String sig) {
        return toResponse(webviewService.handleReturn(new TrainWebviewUseCase.ReturnInput(clientTxnId, sig)));
    }

    private static ResponseEntity<String> toResponse(PageOutput page) {
        return ResponseEntity.status(page.status())
                .contentType(page.contentType())
                .header("Content-Security-Policy", page.csp())
                .cacheControl(CacheControl.noStore())
                .header("Referrer-Policy", "no-referrer")
                .body(page.body());
    }
}
