package com.railcab.ims.legalentity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.BusinessRuleViolationException;
import com.railcab.ims.common.NotFoundException;

@Service
public class LegalEntityService implements LegalEntityServiceUseCase {

    private final LegalEntityRepository repository;

    public LegalEntityService(LegalEntityRepository repository) {
        this.repository = repository;
    }

    @Override
    public CreateOutput create(CreateInput input) {
        if (repository.existsByCodeIgnoreCase(input.code())) {
            throw new BusinessRuleViolationException("UNIQUE-CODE",
                    "A legal entity with code '" + input.code() + "' already exists");
        }
        Instant now = Instant.now();
        LegalEntity legalEntity = LegalEntity.builder()
                .id(UUID.randomUUID().toString())
                .code(input.code())
                .name(input.name())
                .functionalCurrency(input.functionalCurrency())
                .allowNegativeStock(input.allowNegativeStock())
                .active(true)
                .version(0)
                .audit(AuditInfo.createdBy(input.actorId(), now))
                .build();
        return new CreateOutput(repository.save(legalEntity));
    }

    @Override
    public GetOutput get(GetInput input) {
        return new GetOutput(repository.findById(input.id())
                .orElseThrow(() -> new NotFoundException("Legal entity " + input.id() + " not found")));
    }

    @Override
    public ListOutput list(ListInput input) {
        List<LegalEntity> all = repository.findAll();
        return new ListOutput(all);
    }
}
