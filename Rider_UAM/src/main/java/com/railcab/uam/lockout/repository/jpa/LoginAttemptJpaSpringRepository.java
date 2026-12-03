package com.railcab.uam.lockout.repository.jpa;

import com.railcab.uam.lockout.persistence.jpa.LoginAttemptEntity;
import org.springframework.data.jpa.repository.JpaRepository;

interface LoginAttemptJpaSpringRepository extends JpaRepository<LoginAttemptEntity, String> {
}
