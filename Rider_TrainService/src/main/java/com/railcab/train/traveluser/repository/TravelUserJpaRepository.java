package com.railcab.train.traveluser.repository;

import com.railcab.train.traveluser.persistence.TravelUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/** Spring Data repository behind {@link TravelUserJpaAdapter}. */
public interface TravelUserJpaRepository extends JpaRepository<TravelUser, Long>, JpaSpecificationExecutor<TravelUser> {

    /** An owner's travel users, oldest first. */
    List<TravelUser> findByUserIdOrderByCreatedAtAscIdAsc(String userId);

    /** Owned lookup. */
    Optional<TravelUser> findByIdAndUserId(Long id, String userId);

    /** Number of saved travel users of an owner. */
    long countByUserId(String userId);
}
