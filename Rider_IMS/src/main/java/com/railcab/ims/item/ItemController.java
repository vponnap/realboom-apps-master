package com.railcab.ims.item;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.common.PageResult;
import com.railcab.ims.security.ActorContext;

import jakarta.validation.Valid;

/** §5.1 Item & SKU master data (ITM). */
@RestController
public class ItemController {

    private final ItemServiceUseCase service;
    private final ActorContext actorContext;

    public ItemController(ItemServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @PostMapping("/v1/items")
    @ResponseStatus(HttpStatus.CREATED)
    public Item create(@Valid @RequestBody CreateItemRequest r) {
        return service.create(new ItemServiceUseCase.CreateInput(r.sku(), r.description(), r.itemType(), r.baseUom(),
                r.trackingMode(), r.perishable(), r.shelfLifeDays(), r.categoryId(), r.hazmatClass(),
                r.temperatureBand(), actorContext.currentActorId())).item();
    }

    @PutMapping("/v1/items/{id}")
    public Item update(@PathVariable String id, @RequestBody UpdateItemRequest r) {
        return service.update(new ItemServiceUseCase.UpdateInput(id, r.description(), r.baseUom(), r.trackingMode(),
                r.perishable(), r.shelfLifeDays(), r.categoryId(), r.hazmatClass(), r.temperatureBand(),
                actorContext.currentActorId())).item();
    }

    @GetMapping("/v1/items/{id}")
    public Item get(@PathVariable String id) {
        return service.get(new ItemServiceUseCase.GetInput(id)).item();
    }

    @GetMapping("/v1/items")
    public PageResult<Item> search(@RequestParam(required = false, defaultValue = "") String query,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.search(new ItemServiceUseCase.SearchInput(query, page, size)).items();
    }

    @PostMapping("/v1/items/{id}/submit")
    public Item submit(@PathVariable String id) {
        return service.submit(new ItemServiceUseCase.SubmitInput(id, actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/approve")
    public Item approve(@PathVariable String id) {
        return service.approve(new ItemServiceUseCase.ApproveInput(id, actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/reject")
    public Item reject(@PathVariable String id, @RequestBody ReasonedActionRequest r) {
        return service.reject(new ItemServiceUseCase.RejectInput(id, r.reason(), actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/restrict")
    public Item restrict(@PathVariable String id) {
        return service.restrict(new ItemServiceUseCase.RestrictInput(id, actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/discontinue")
    public Item discontinue(@PathVariable String id, @RequestBody ReasonedActionRequest r) {
        return service.discontinue(new ItemServiceUseCase.DiscontinueInput(id, r.reason(), r.override(),
                actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/reinstate")
    public Item reinstate(@PathVariable String id, @RequestBody ReasonedActionRequest r) {
        return service.reinstate(new ItemServiceUseCase.ReinstateInput(id, r.reason(), actorContext.currentActorId())).item();
    }

    @PostMapping("/v1/items/{id}/obsolete")
    public Item obsolete(@PathVariable String id) {
        return service.obsolete(new ItemServiceUseCase.ObsoleteInput(id, actorContext.currentActorId())).item();
    }
}
