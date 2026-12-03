package com.railcab.franchise.adapter.in.web;



import com.railcab.franchise.common.money.PositiveMoney;
import com.railcab.franchise.common.money.Money;
import java.time.LocalDate;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SaleSplitUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Service-to-service: how a sale is split by the commission plan in force (the platform's share, the provider's share, GST).
 * Reachable with the shared {@code X-Rider-Service-Token} only, not in the gateway's catalogue. The organization is the sale's
 * (the tenant of the booking), named by the caller. A read: it books nothing and is safe to repeat.
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/sales")
@Tag(name = "Sale split (internal)", description = "The one rule for how a sale is shared between platform, provider and others.")
public class InternalSaleSplitController {

    private final SaleSplitUseCase splits;
    private final CommonRequestMapper requestMapper;

    public InternalSaleSplitController(SaleSplitUseCase splits, CommonRequestMapper requestMapper) {
        this.splits = splits;
        this.requestMapper = requestMapper;
    }

    /**
     * The sale. {@code franchiseId} is its operating franchise, left out for a sale the organization runs itself; {@code providerUserId}
     * (the driver) makes their own franchise's plan apply when they are an active DRIVER member of one (D9). {@code gross} is
     * {@code {code, value}}; the answer's amounts are in its currency.
     */
    public record SplitRequest(
            @NotBlank @Size(max = 64) String tenantId,
            @Size(max = 64) String franchiseId,
            @NotBlank @Size(max = 100) String vertical,
            @Size(max = 20) String cityCode,
            @NotNull @PositiveMoney Money gross,
            @NotNull LocalDate occurredOn,
            @Size(max = 60) String eventType,
            @Size(max = 64) String providerUserId) {
    }

    @Operation(summary = "Split a sale by the plan in force",
            description = "The plan of the provider's own franchise (an active DRIVER member), else of the sale's franchise, else the organization's city + vertical, vertical or platform plan, on the day. "
                    + "Answers each party's share, the GST part, the platform fee and the provider share. 404 when no plan is in force. "
                    + "Payload is a SplitRequest.")
    @PostMapping("/splits")
    public ResponseEntity<CommonResponseObject> split(@Valid @RequestBody CommonRequestObject body) {
        SplitRequest r = requestMapper.requireRequestObject(body, SplitRequest.class);
        return ResponseEntity.ok(CommonResponseObject.success(MoneyResponses.split(splits.split(new SaleSplitUseCase.SaleQuery(
                r.tenantId(), r.franchiseId(), r.vertical(), r.cityCode(), r.gross().value(), r.occurredOn(), r.eventType(), r.providerUserId())),
                r.gross().code())));
    }
}
