package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.mapper.ReferralMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoReferralRepositoryImpl implements ReferralRepository {

    private final SpringDataReferralMongoRepository springDataReferralMongoRepository;
    private final ReferralMapper referralMapper;

    @Override
    public Referral save(Referral referral) {
        var saved = springDataReferralMongoRepository.save(referralMapper.toDocument(referral));
        return referralMapper.toDomain(saved);
    }

    @Override
    public List<Referral> findByReferrerProfileId(String referrerProfileId) {
        return springDataReferralMongoRepository.findByReferrerProfileId(referrerProfileId).stream()
                .map(referralMapper::toDomain)
                .toList();
    }

    @Override
    public List<Referral> findByAgentUserId(String agentUserId) {
        return springDataReferralMongoRepository.findByAgentUserId(agentUserId).stream()
                .map(referralMapper::toDomain)
                .toList();
    }

    @Override
    public List<Referral> findByReferredUserId(String referredUserId) {
        return springDataReferralMongoRepository.findByReferredUserId(referredUserId).stream()
                .map(referralMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataReferralMongoRepository.count();
    }
}
