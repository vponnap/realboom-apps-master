package com.matrimonial.api.service.interest;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Interest;
import com.matrimonial.api.repository.InterestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * MutualMatch is new; before it existed, an ACCEPTED Interest alone signified a match.
 * Runs on every boot (not a one-off Flyway-style migration, since the Mongo backend has
 * no migration mechanism) and is cheap and idempotent - MutualMatchService.createOrReactivate
 * no-ops for pairs that already have a match record.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MutualMatchBackfillRunner implements ApplicationRunner {

    private final InterestRepository interestRepository;
    private final MutualMatchService mutualMatchService;

    @Override
    public void run(ApplicationArguments args) {
        int created = 0;
        for (Interest interest : interestRepository.findByStatus(DomainEnums.InterestStatus.ACCEPTED)) {
            if (!mutualMatchService.isActiveMatch(interest.getSenderProfileId(), interest.getReceiverProfileId())) {
                mutualMatchService.createOrReactivate(interest.getSenderProfileId(), interest.getReceiverProfileId(), interest.getId());
                created++;
            }
        }
        if (created > 0) {
            log.info("MutualMatch backfill: created {} match record(s) from pre-existing accepted interests", created);
        }
    }
}
