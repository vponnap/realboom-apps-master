package com.railcab.uam.mfa.repository.jpa;

import com.railcab.uam.mfa.persistence.jpa.UserMfaEntity;
import com.railcab.uam.enums.UamEnums.MfaType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface UserMfaJpaSpringRepository extends JpaRepository<UserMfaEntity, String> {
    List<UserMfaEntity> findByUserId(String userId);

    Optional<UserMfaEntity> findByUserIdAndMfaType(String userId, MfaType mfaType);
}
