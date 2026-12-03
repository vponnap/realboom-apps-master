package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.LocationRequests.LocationResponse;
import com.railcab.franchise.application.LocationUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.location.LocationFilter;
import com.railcab.franchise.domain.location.LocationRules;
import com.railcab.franchise.domain.location.LocationType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The place picker of the franchise form: the usable places (active, under active parents) a franchise can be given, for whoever
 * may open or change a franchise (privileges {@code FRANCHISE_PLACE_OPTION_LIST} and {@code FRANCHISE_PLACE_OPTION_CHILDREN_LIST}),
 * without the place administration privileges of the Locations screen. Read only; places are shared reference data, so nothing
 * here is organization data.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/place-options")
@Tag(name = "Franchise place options", description = "Usable places for the franchise form's place picker.")
public class FranchisePlaceOptionsController {

    private final LocationUseCase places;

    public FranchisePlaceOptionsController(LocationUseCase places) {
        this.places = places;
    }

    @Operation(summary = "List places a franchise can cover",
            description = "Usable places only (active and under active parents), filtered by countryCode, type and q (part of the name or code). "
                    + "Paged (size capped at 100), ordered by display order, name, id.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String countryCode, @RequestParam(required = false) String type,
                                     @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        LocationFilter filter = new LocationFilter(blank(countryCode) ? null : LocationRules.country(countryCode),
                EnumParser.parseOrNull(LocationType.class, type, "type"), null, null, null, true, blank(q) ? null : q.trim());
        return CommonResponseObject.success(places.search(filter, new Paging.Query(page, size)).map(LocationResponse::of));
    }

    @Operation(summary = "List the usable places directly under a place",
            description = "For the cascading picker (state, then district, then city, then ward). q narrows by name or code. Paged.")
    @GetMapping("/{id}/children")
    public CommonResponseObject children(@PathVariable String id, @RequestParam(required = false) String q,
                                         @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(places.children(id, false, blank(q) ? null : q.trim(), new Paging.Query(page, size))
                .map(LocationResponse::of));
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
