package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataSearchActivityJpaRepository extends JpaRepository<SearchActivityEntity, String> {
    long countByProfileIdAndSearchedAtGreaterThanEqualAndSearchedAtLessThan(String profileId, java.time.Instant from, java.time.Instant to);
}
