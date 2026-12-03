package com.railcab.train.traveluser.repository;

import com.railcab.train.persistence.TenantSpecifications;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.common.PageResult;
import com.railcab.train.persistence.PageRequests;
import com.railcab.train.persistence.SearchPatterns;
import com.railcab.train.traveluser.persistence.TravelUser;
import jakarta.persistence.criteria.Predicate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** JPA implementation of {@link TravelUserRepository}; active when {@code railcab.train.persistence.type=postgres}. */
@Repository
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class TravelUserJpaAdapter implements TravelUserRepository {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final TravelUserJpaRepository jpa;

    /**
     * Creates the adapter.
     *
     * @param jpa the Spring Data repository
     */
    public TravelUserJpaAdapter(TravelUserJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public TravelUser save(TravelUser travelUser) {
        if (travelUser.getId() == null && travelUser.getTenantId() == null) {
            travelUser.setTenantId(TenantAccess.stamp());
        }
        return jpa.save(travelUser);
    }

    @Override
    public Optional<TravelUser> findById(Long id) {
        return jpa.findById(id).filter(t -> TenantAccess.canSee(t.getTenantId()));
    }

    @Override
    public Optional<TravelUser> findByIdAndUserId(Long id, String userId) {
        return jpa.findByIdAndUserId(id, userId).filter(t -> TenantAccess.canSee(t.getTenantId()));
    }

    @Override
    public List<TravelUser> findByUserId(String userId) {
        return jpa.findByUserIdOrderByCreatedAtAscIdAsc(userId).stream()
                .filter(t -> TenantAccess.canSee(t.getTenantId())).toList();
    }

    @Override
    public long countByUserId(String userId) {
        return findByUserId(userId).size();
    }

    @Override
    public void deleteById(Long id) {
        jpa.deleteById(id);
    }

    @Override
    public PageResult<TravelUser> searchForAdmin(String gender, String search, int page, int size) {
        List<String> genders = genderBucket(gender);
        String pattern = SearchPatterns.contains(search);
        Specification<TravelUser> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            all.add(TenantSpecifications.visible(root, cb));
            if (!genders.isEmpty()) {
                all.add(cb.upper(root.<String>get("gender")).in(genders));
            }
            if (pattern != null) {
                all.add(cb.or(
                        cb.like(cb.lower(root.<String>get("fullName")), pattern, SearchPatterns.ESCAPE),
                        cb.like(cb.lower(root.<String>get("userId")), pattern, SearchPatterns.ESCAPE)));
            }
            return cb.and(all.toArray(new Predicate[0]));
        };
        return PageResult.from(jpa.findAll(spec, PageRequests.of(page, size, NEWEST_FIRST)));
    }

    private static List<String> genderBucket(String gender) {
        if (gender == null) {
            return List.of();
        }
        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "male" -> List.of("MALE", "M");
            case "female" -> List.of("FEMALE", "F");
            case "other" -> List.of("OTHER");
            default -> List.of();
        };
    }
}
