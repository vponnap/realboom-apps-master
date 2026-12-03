package com.railcab.train.admin.pnr;

import com.railcab.train.common.CommonResponseObject;
import com.railcab.train.search.SearchInputValidator;
import com.railcab.train.search.TrainPnrService;
import com.railcab.train.search.dto.PnrStatusResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin PNR lookup. Same data as the public search endpoint but authenticated by the gateway privilege and not
 * subject to the per-client search rate limit (admins look up many PNRs from one office address).
 */
@RestController
@RequestMapping("/api/v1/train/admin/pnr")
@Tag(name = "Admin train PNR", description = "PNR status lookup for admins.")
public class AdminPnrController {

    private final TrainPnrService pnrService;

    /** @param pnrService the PNR enquiry service */
    public AdminPnrController(TrainPnrService pnrService) {
        this.pnrService = pnrService;
    }

    /** PNR status without the per-IP rate limiter. */
    @Operation(summary = "PNR status (admin)",
            description = "Status of a 10 digit PNR with station names added; the response is a PnrStatusResponse.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "PNR status"),
            @ApiResponse(responseCode = "400", description = "PNR is not 10 digits"),
            @ApiResponse(responseCode = "502", description = "IRCTC error"),
            @ApiResponse(responseCode = "503", description = "IRCTC temporarily unavailable"),
            @ApiResponse(responseCode = "504", description = "IRCTC timed out")})
    @GetMapping("/{pnr}")
    public ResponseEntity<CommonResponseObject> pnr(@Parameter(description = "10 digit PNR") @PathVariable String pnr) {
        PnrStatusResponse status = pnrService.lookupStatus(SearchInputValidator.pnr(pnr));
        return ResponseEntity.ok(CommonResponseObject.success(status));
    }
}
