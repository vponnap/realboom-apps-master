package com.railcab.ims.counting.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.ims.counting.persistence.jpa.CountEntity;

interface CountJpaSpringRepository extends JpaRepository<CountEntity, String> {
}
