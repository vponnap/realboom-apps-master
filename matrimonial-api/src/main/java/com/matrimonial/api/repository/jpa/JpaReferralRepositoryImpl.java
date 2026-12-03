package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.repository.ReferralRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaReferralRepositoryImpl implements ReferralRepository {

    private final SpringDataReferralJpaRepository springDataReferralJpaRepository;
    private final ReferralEntityMapper referralEntityMapper;

    @Override
    public Referral save(Referral referral) {
        var saved = springDataReferralJpaRepository.save(referralEntityMapper.toEntity(referral));
        return referralEntityMapper.toDomain(saved);
    }

    @Override
    public List<Referral> findByReferrerProfileId(String referrerProfileId) {
        return springDataReferralJpaRepository.findByReferrerProfileId(referrerProfileId).stream()
                .map(referralEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Referral> findByAgentUserId(String agentUserId) {
        return springDataReferralJpaRepository.findByAgentUserId(agentUserId).stream()
                .map(referralEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Referral> findByReferredUserId(String referredUserId) {
        return springDataReferralJpaRepository.findByReferredUserId(referredUserId).stream()
                .map(referralEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataReferralJpaRepository.count();
    }
}
