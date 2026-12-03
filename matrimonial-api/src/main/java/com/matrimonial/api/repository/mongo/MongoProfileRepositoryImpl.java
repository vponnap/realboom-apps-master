package com.matrimonial.api.repository.mongo;


import org.bson.types.Decimal128;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.ProfileSearchCriteria;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.document.ProfileDocument;
import com.matrimonial.api.repository.mapper.ProfileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@org.springframework.context.annotation.Profile("mongo")
@RequiredArgsConstructor
public class MongoProfileRepositoryImpl implements ProfileRepository {

    private final SpringDataProfileMongoRepository springDataProfileMongoRepository;
    private final ProfileMapper profileMapper;
    private final MongoTemplate mongoTemplate;

    @Override
    public Profile save(Profile profile) {
        var saved = springDataProfileMongoRepository.save(profileMapper.toDocument(profile));
        return profileMapper.toDomain(saved);
    }

    @Override
    public Optional<Profile> findById(String id) {
        return springDataProfileMongoRepository.findById(id).map(profileMapper::toDomain);
    }

    @Override
    public Optional<Profile> findByUserId(String userId) {
        return springDataProfileMongoRepository.findByUserId(userId).map(profileMapper::toDomain);
    }

    @Override
    public boolean existsByUserId(String userId) {
        return springDataProfileMongoRepository.existsByUserId(userId);
    }

    @Override
    public Optional<Profile> findByReferralCode(String referralCode) {
        return springDataProfileMongoRepository.findByReferralCode(referralCode).map(profileMapper::toDomain);
    }

    @Override
    public boolean existsByReferralCode(String referralCode) {
        return springDataProfileMongoRepository.existsByReferralCode(referralCode);
    }

    @Override
    public Page<Profile> search(ProfileSearchCriteria criteria, Pageable pageable) {
        List<Criteria> conditions = new java.util.ArrayList<>();

        if (criteria.getExcludeProfileId() != null) {
            conditions.add(Criteria.where("id").ne(criteria.getExcludeProfileId()));
        }
        if (criteria.getFullNameContains() != null && !criteria.getFullNameContains().isBlank()) {
            conditions.add(Criteria.where("fullName")
                    .regex(java.util.regex.Pattern.quote(criteria.getFullNameContains().trim()), "i"));
        }
        if (criteria.getGender() != null) {
            conditions.add(Criteria.where("gender").is(criteria.getGender()));
        }
        if (criteria.getDateOfBirthFrom() != null || criteria.getDateOfBirthTo() != null) {
            Criteria dobCriteria = Criteria.where("dateOfBirth");
            if (criteria.getDateOfBirthFrom() != null) {
                dobCriteria = dobCriteria.gte(criteria.getDateOfBirthFrom());
            }
            if (criteria.getDateOfBirthTo() != null) {
                dobCriteria = dobCriteria.lte(criteria.getDateOfBirthTo());
            }
            conditions.add(dobCriteria);
        }
        if (criteria.getCity() != null) {
            conditions.add(Criteria.where("city").regex("^" + java.util.regex.Pattern.quote(criteria.getCity()) + "$", "i"));
        }
        if (criteria.getState() != null) {
            conditions.add(Criteria.where("state").regex("^" + java.util.regex.Pattern.quote(criteria.getState()) + "$", "i"));
        }
        if (criteria.getCountry() != null) {
            conditions.add(Criteria.where("country").regex("^" + java.util.regex.Pattern.quote(criteria.getCountry()) + "$", "i"));
        }
        if (criteria.getCommunity() != null) {
            conditions.add(Criteria.where("community").regex("^" + java.util.regex.Pattern.quote(criteria.getCommunity()) + "$", "i"));
        }
        if (criteria.getReligion() != null) {
            conditions.add(Criteria.where("religion").regex("^" + java.util.regex.Pattern.quote(criteria.getReligion()) + "$", "i"));
        }
        if (criteria.getEducation() != null) {
            conditions.add(Criteria.where("education").regex("^" + java.util.regex.Pattern.quote(criteria.getEducation()) + "$", "i"));
        }
        if (criteria.getProfession() != null) {
            conditions.add(Criteria.where("profession").regex("^" + java.util.regex.Pattern.quote(criteria.getProfession()) + "$", "i"));
        }
        if (criteria.getDiet() != null) {
            conditions.add(Criteria.where("diet").is(criteria.getDiet()));
        }
        if (criteria.getFamilyType() != null) {
            conditions.add(Criteria.where("familyType").is(criteria.getFamilyType()));
        }
        if (criteria.getReviewStatus() != null) {
            conditions.add(Criteria.where("reviewStatus").is(criteria.getReviewStatus()));
        }
        if (criteria.getHeightCmMin() != null || criteria.getHeightCmMax() != null) {
            Criteria heightCriteria = Criteria.where("heightCm");
            if (criteria.getHeightCmMin() != null) {
                heightCriteria = heightCriteria.gte(criteria.getHeightCmMin());
            }
            if (criteria.getHeightCmMax() != null) {
                heightCriteria = heightCriteria.lte(criteria.getHeightCmMax());
            }
            conditions.add(heightCriteria);
        }
        if (criteria.getMaritalStatus() != null) {
            conditions.add(Criteria.where("maritalStatus").is(criteria.getMaritalStatus()));
        }
        if (criteria.getMinAnnualIncome() != null || criteria.getMaxAnnualIncome() != null) {
            Criteria incomeCriteria = Criteria.where("annualIncome");
            if (criteria.getMinAnnualIncome() != null) {
                incomeCriteria = incomeCriteria.gte(new Decimal128(criteria.getMinAnnualIncome()));
            }
            if (criteria.getMaxAnnualIncome() != null) {
                incomeCriteria = incomeCriteria.lte(new Decimal128(criteria.getMaxAnnualIncome()));
            }
            conditions.add(incomeCriteria);
        }

        Query query = new Query();
        if (!conditions.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(conditions.toArray(new Criteria[0])));
        }

        long total = mongoTemplate.count(query, ProfileDocument.class);
        query.with(pageable);

        List<Profile> content = mongoTemplate.find(query, ProfileDocument.class).stream()
                .map(profileMapper::toDomain)
                .toList();
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public long count() {
        return springDataProfileMongoRepository.count();
    }

    @Override
    public long countByReviewStatus(DomainEnums.ReviewStatus reviewStatus) {
        return springDataProfileMongoRepository.countByReviewStatus(reviewStatus);
    }

    @Override
    public List<Profile> findCreatedBetween(Instant from, Instant to) {
        return springDataProfileMongoRepository.findCreatedBetween(from, to).stream()
                .map(profileMapper::toDomain)
                .toList();
    }

    @Override
    public List<Profile> findByReviewStatus(DomainEnums.ReviewStatus reviewStatus) {
        return springDataProfileMongoRepository.findByReviewStatus(reviewStatus).stream()
                .map(profileMapper::toDomain)
                .toList();
    }
}
