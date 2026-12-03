package com.railcab.ims.location;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.security.ActorContext;

import jakarta.validation.Valid;

/** §5.2 Warehouse, zone & bin management (LOC). */
@RestController
public class LocationController {

    private final LocationServiceUseCase service;
    private final ActorContext actorContext;

    public LocationController(LocationServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @PostMapping("/v1/sites")
    @ResponseStatus(HttpStatus.CREATED)
    public Location createSite(@Valid @RequestBody CreateSiteRequest request) {
        return service.createSite(new LocationServiceUseCase.CreateSiteInput(request.code(), request.name(),
                request.legalEntityId(), request.timezone(), actorContext.currentActorId())).location();
    }

    @GetMapping("/v1/sites")
    public List<Location> listSites() {
        return service.listSites(new LocationServiceUseCase.ListSitesInput()).locations();
    }

    @PostMapping("/v1/locations")
    @ResponseStatus(HttpStatus.CREATED)
    public Location createChild(@Valid @RequestBody CreateChildLocationRequest request) {
        return service.createChild(new LocationServiceUseCase.CreateChildInput(request.parentId(), request.code(),
                request.name(), request.level(), request.locationType(), request.pickSequence(),
                request.capacityWeight(), request.capacityVolume(), request.mixingRule(), request.temperatureBand(),
                request.hazmatAllowed(), request.pickable(), request.countable(), actorContext.currentActorId())).location();
    }

    @GetMapping("/v1/locations/{id}")
    public Location get(@PathVariable String id) {
        return service.get(new LocationServiceUseCase.GetInput(id)).location();
    }

    @GetMapping("/v1/locations")
    public List<Location> listBySite(@RequestParam String siteId) {
        return service.listBySite(new LocationServiceUseCase.ListBySiteInput(siteId)).locations();
    }

    @PostMapping("/v1/locations/{id}/status")
    public Location changeStatus(@PathVariable String id, @Valid @RequestBody ChangeLocationStatusRequest request) {
        return service.changeStatus(new LocationServiceUseCase.ChangeStatusInput(id, request.action(),
                request.reason(), actorContext.currentActorId())).location();
    }
}
