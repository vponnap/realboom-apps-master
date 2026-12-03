package com.railcab.franchise.adapter.in.web;

import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.DemandVoteUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.demand.DemandIntent;
import com.railcab.franchise.domain.demand.DemandPlace;
import com.railcab.franchise.domain.demand.DemandVoteStore.PlaceDemand;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Demand votes: a person asks for service in a place no franchise serves yet ({@code FRANCHISE_DEMAND_VOTE_CREATE}), and the
 * organization's franchise admins see the counts per place ({@code FRANCHISE_DEMAND_SUMMARY_LIST}). The organization and the
 * person come from the token; admins see counts only, never who voted.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/demand-votes")
@Tag(name = "Franchise demand votes", description = "Requests for service in places no franchise serves, for planning franchises.")
public class DemandVoteController {

    private final DemandVoteUseCase demand;
    private final CommonRequestMapper requestMapper;

    public DemandVoteController(DemandVoteUseCase demand, CommonRequestMapper requestMapper) {
        this.demand = demand;
        this.requestMapper = requestMapper;
    }

    @Schema(description = "A request for service in a place.")
    public record DemandVoteRequest(
            @Schema(description = "Application asked for", example = "BESTRIDE_RIDER_APP") @NotBlank @Size(max = 100) String applicationCode,
            @Schema(description = "The place (from the ride refusal or a place picker)") @NotBlank @Size(max = 64) String locationId,
            @Schema(description = "CUSTOMER (wants the service), PROVIDER (wants to work there) or PARTNER (wants to run the franchise)",
                    example = "CUSTOMER") @NotBlank String intent) {
    }

    /** One place of the planning view. */
    public record PlaceDemandView(String locationId, String code, String name, String type, long total, long customers,
                                  long providers, long partners, boolean covered, String coveringFranchiseCode) {

        static PlaceDemandView from(PlaceDemand d) {
            return new PlaceDemandView(d.locationId(), d.code(), d.name(), d.type(), d.total(), d.customers(), d.providers(),
                    d.partners(), d.covered(), d.coveringFranchiseCode());
        }
    }

    @Operation(summary = "Ask for service in a place",
            description = "Records the signed-in person's vote: 201 when new, 200 when they had already asked for the place and application "
                    + "(nothing changes). 404 for an unknown or switched-off place, 400 for an application the organization does not use. "
                    + "Payload is a DemandVoteRequest.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> vote(@Valid @RequestBody CommonRequestObject body) {
        DemandVoteRequest r = requestMapper.requireRequestObject(body, DemandVoteRequest.class);
        DemandVoteUseCase.VoteResult result = demand.vote(CallerContext.tenant(), CallerContext.userId(), r.applicationCode(), r.locationId(),
                EnumParser.parse(DemandIntent.class, r.intent(), "intent"));
        return ResponseEntity.status(result.recorded() ? HttpStatus.CREATED : HttpStatus.OK).body(CommonResponseObject.success(result));
    }

    @Operation(summary = "The place to ask for service in",
            description = "For the \"ask for service here\" prompt of the apps (privilege FRANCHISE_DEMAND_PLACE_READ). By a map point "
                    + "(lat and lng: the place linked to the operating city containing it) or, without one, by a profile city name and "
                    + "optionally its state (the one active city, municipality or town of that name). Answers found=false when there is "
                    + "no place, and covered=true when a franchise already covers it for the application: the app shows the prompt only "
                    + "for a found place that is not covered. 400 for neither a point nor a city, or an application the organization "
                    + "does not use. The organization is the caller's.")
    @GetMapping("/place")
    public CommonResponseObject place(@RequestParam String applicationCode, @RequestParam(required = false) Double lat,
                                      @RequestParam(required = false) Double lng, @RequestParam(required = false) String city,
                                      @RequestParam(required = false) String state) {
        DemandPlace place = demand.place(CallerContext.tenant(), applicationCode, lat, lng, city, state);
        return CommonResponseObject.success(new DemandPlaceView(place.found(), place.locationId(), place.code(), place.name(),
                place.type(), place.covered(), place.coveringFranchiseCode()));
    }

    /** The place for the prompt, with "covered" spelled out. */
    record DemandPlaceView(boolean found, String locationId, String code, String name, String type, boolean covered,
                           String coveringFranchiseCode) {
    }

    @Operation(summary = "Demand per place",
            description = "The places directly under parentId (the top places when left out) that have votes, each with its own votes and those "
                    + "of every place below it, by intent, and the franchise already covering it. Most votes first; paged (size up to 100).")
    @GetMapping("/summary")
    public CommonResponseObject summary(@RequestParam String applicationCode, @RequestParam(required = false) String parentId,
                                        @RequestParam(required = false) Instant from, @RequestParam(required = false) Instant to,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(demand.summary(CallerContext.tenant(), applicationCode, parentId, from, to,
                new Paging.Query(page, size)).map(PlaceDemandView::from));
    }
}
