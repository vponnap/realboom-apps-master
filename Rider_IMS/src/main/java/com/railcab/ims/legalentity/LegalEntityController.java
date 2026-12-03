package com.railcab.ims.legalentity;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.ims.security.ActorContext;

import jakarta.validation.Valid;

/** Legal-entity master data (§4.1) — minimal CRUD; the fiscal-calendar/period-close half arrives with VAL. */
@RestController
public class LegalEntityController {

    private final LegalEntityServiceUseCase service;
    private final ActorContext actorContext;

    public LegalEntityController(LegalEntityServiceUseCase service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @PostMapping("/v1/legal-entities")
    @ResponseStatus(HttpStatus.CREATED)
    public LegalEntity create(@Valid @RequestBody UpsertLegalEntityRequest request) {
        return service.create(new LegalEntityServiceUseCase.CreateInput(request.code(), request.name(),
                request.functionalCurrency(), request.allowNegativeStock(), actorContext.currentActorId())).legalEntity();
    }

    @GetMapping("/v1/legal-entities/{id}")
    public LegalEntity get(@PathVariable String id) {
        return service.get(new LegalEntityServiceUseCase.GetInput(id)).legalEntity();
    }

    @GetMapping("/v1/legal-entities")
    public List<LegalEntity> list() {
        return service.list(new LegalEntityServiceUseCase.ListInput()).legalEntities();
    }
}
