package com.railcab.ims.legalentity;

import java.util.List;

public interface LegalEntityServiceUseCase {

    record CreateInput(String code, String name, String functionalCurrency, boolean allowNegativeStock,
                        String actorId) {}
    record CreateOutput(LegalEntity legalEntity) {}
    CreateOutput create(CreateInput input);

    record GetInput(String id) {}
    record GetOutput(LegalEntity legalEntity) {}
    GetOutput get(GetInput input);

    record ListInput() {}
    record ListOutput(List<LegalEntity> legalEntities) {}
    ListOutput list(ListInput input);
}
