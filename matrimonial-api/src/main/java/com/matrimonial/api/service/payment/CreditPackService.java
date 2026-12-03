package com.matrimonial.api.service.payment;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.domain.CreditPack;
import com.matrimonial.api.dto.CreateCreditPackRequest;
import com.matrimonial.api.dto.CreditPackResponse;
import com.matrimonial.api.exception.CreditPackNotFoundException;
import com.matrimonial.api.exception.DuplicateCreditPackException;
import com.matrimonial.api.repository.CreditPackRepository;
import com.matrimonial.api.util.InMemoryPaginator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

/** Ops-managed one-time-purchase catalog - soft-toggled active/inactive, mirrors SubscriptionPlanService. */
@Service
@RequiredArgsConstructor
public class CreditPackService {

    private final CreditPackRepository creditPackRepository;

    public CreditPackResponse create(CreateCreditPackRequest request) {
        boolean duplicateActiveName = creditPackRepository.findByActiveTrue().stream()
                .anyMatch(pack -> pack.getName().equalsIgnoreCase(request.getName()));
        if (duplicateActiveName) {
            throw new DuplicateCreditPackException();
        }

        CreditPack pack = creditPackRepository.save(CreditPack.builder()
                .name(request.getName())
                .creditType(request.getCreditType())
                .creditAmount(request.getCreditAmount())
                .price(request.getPrice().value())
                .currency(request.getPrice().code())
                .active(true)
                .createdAt(Instant.now())
                .build());

        return toResponse(pack);
    }

    public Page<CreditPackResponse> listAll(Pageable pageable) {
        List<CreditPackResponse> all = creditPackRepository.findAll().stream().map(this::toResponse).toList();
        return InMemoryPaginator.paginate(all, pageable, Comparator.comparing(CreditPackResponse::getName));
    }

    public Page<CreditPackResponse> listActive(Pageable pageable) {
        List<CreditPackResponse> active = creditPackRepository.findByActiveTrue().stream().map(this::toResponse).toList();
        return InMemoryPaginator.paginate(active, pageable, Comparator.comparing(CreditPackResponse::getName));
    }

    public CreditPackResponse deactivate(String id) {
        CreditPack pack = creditPackRepository.findById(id).orElseThrow(CreditPackNotFoundException::new);
        pack.setActive(false);
        return toResponse(creditPackRepository.save(pack));
    }

    CreditPack findActiveOrThrow(String id) {
        CreditPack pack = findByIdOrThrow(id);
        if (!pack.isActive()) {
            throw new CreditPackNotFoundException();
        }
        return pack;
    }

    /** Unlike findActiveOrThrow, doesn't require the pack to still be active - used to fulfil a purchase against a pack that was deactivated after the purchase was made. */
    CreditPack findByIdOrThrow(String id) {
        return creditPackRepository.findById(id).orElseThrow(CreditPackNotFoundException::new);
    }

    private CreditPackResponse toResponse(CreditPack pack) {
        return CreditPackResponse.builder()
                .id(pack.getId())
                .name(pack.getName())
                .creditType(pack.getCreditType())
                .creditAmount(pack.getCreditAmount())
                .price(Money.ofNullable(pack.getPrice(), pack.getCurrency()))
                .active(pack.isActive())
                .build();
    }
}
