package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.repository.ProfileRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@org.springframework.context.annotation.Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaProfileRepositoryImpl implements ProfileRepository {

    private final SpringDataProfileJpaRepository springDataProfileJpaRepository;
    private final ProfileEntityMapper profileEntityMapper;

    @Override
    public Profile save(Profile profile) {
        var saved = springDataProfileJpaRepository.save(profileEntityMapper.toEntity(profile));
        return profileEntityMapper.toDomain(saved);
    }

    @Override
    public Optional<Profile> findById(String id) {
        return springDataProfileJpaRepository.findById(id).map(profileEntityMapper::toDomain);
    }

    @Override
    public Optional<Profile> findByUserId(String userId) {
        return springDataProfileJpaRepository.findByUserId(userId).map(profileEntityMapper::toDomain);
    }

    @Override
    public boolean existsByUserId(String userId) {
        return springDataProfileJpaRepository.existsByUserId(userId);
    }

    @Override
    public Optional<Profile> findByReferralCode(String referralCode) {
        return springDataProfileJpaRepository.findByReferralCode(referralCode).map(profileEntityMapper::toDomain);
    }

    @Override
    public boolean existsByReferralCode(String referralCode) {
        return springDataProfileJpaRepository.existsByReferralCode(referralCode);
    }

    @Override
    public Page<Profile> search(ProfileSearchCriteria criteria, Pageable pageable) {
        Specification<ProfileEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (criteria.getExcludeProfileId() != null) {
                predicates.add(cb.notEqual(root.get("id"), criteria.getExcludeProfileId()));
            }
            if (criteria.getFullNameContains() != null && !criteria.getFullNameContains().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("fullName")),
                        "%" + criteria.getFullNameContains().trim().toLowerCase() + "%"));
            }
            if (criteria.getGender() != null) {
                predicates.add(cb.equal(root.get("gender"), criteria.getGender()));
            }
            if (criteria.getDateOfBirthFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dateOfBirth"), criteria.getDateOfBirthFrom()));
            }
            if (criteria.getDateOfBirthTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dateOfBirth"), criteria.getDateOfBirthTo()));
            }
            if (criteria.getCity() != null) {
                predicates.add(cb.equal(cb.lower(root.get("city")), criteria.getCity().toLowerCase()));
            }
            if (criteria.getState() != null) {
                predicates.add(cb.equal(cb.lower(root.get("state")), criteria.getState().toLowerCase()));
            }
            if (criteria.getCountry() != null) {
                predicates.add(cb.equal(cb.lower(root.get("country")), criteria.getCountry().toLowerCase()));
            }
            if (criteria.getCommunity() != null) {
                predicates.add(cb.equal(cb.lower(root.get("community")), criteria.getCommunity().toLowerCase()));
            }
            if (criteria.getReligion() != null) {
                predicates.add(cb.equal(cb.lower(root.get("religion")), criteria.getReligion().toLowerCase()));
            }
            if (criteria.getEducation() != null) {
                predicates.add(cb.equal(cb.lower(root.get("education")), criteria.getEducation().toLowerCase()));
            }
            if (criteria.getProfession() != null) {
                predicates.add(cb.equal(cb.lower(root.get("profession")), criteria.getProfession().toLowerCase()));
            }
            if (criteria.getDiet() != null) {
                predicates.add(cb.equal(root.get("diet"), criteria.getDiet()));
            }
            if (criteria.getFamilyType() != null) {
                predicates.add(cb.equal(root.get("familyType"), criteria.getFamilyType()));
            }
            if (criteria.getReviewStatus() != null) {
                predicates.add(cb.equal(root.get("reviewStatus"), criteria.getReviewStatus()));
            }
            if (criteria.getHeightCmMin() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("heightCm"), criteria.getHeightCmMin()));
            }
            if (criteria.getHeightCmMax() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("heightCm"), criteria.getHeightCmMax()));
            }
            if (criteria.getMaritalStatus() != null) {
                predicates.add(cb.equal(root.get("maritalStatus"), criteria.getMaritalStatus()));
            }
            if (criteria.getMinAnnualIncome() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("annualIncome"), criteria.getMinAnnualIncome()));
            }
            if (criteria.getMaxAnnualIncome() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("annualIncome"), criteria.getMaxAnnualIncome()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return springDataProfileJpaRepository.findAll(spec, pageable).map(profileEntityMapper::toDomain);
    }

    @Override
    public long count() {
        return springDataProfileJpaRepository.count();
    }

    @Override
    public long countByReviewStatus(DomainEnums.ReviewStatus reviewStatus) {
        return springDataProfileJpaRepository.countByReviewStatus(reviewStatus);
    }

    @Override
    public List<Profile> findCreatedBetween(Instant from, Instant to) {
        return springDataProfileJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(profileEntityMapper::toDomain)
                .toList();
    }

    @Override
    public List<Profile> findByReviewStatus(DomainEnums.ReviewStatus reviewStatus) {
        return springDataProfileJpaRepository.findByReviewStatus(reviewStatus).stream()
                .map(profileEntityMapper::toDomain)
                .toList();
    }
}
