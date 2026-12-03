package com.railcab.uam.lockout.repository;

import com.railcab.uam.lockout.UserLoginSecurity;

import java.util.Optional;

public interface UserLoginSecurityRepository {
    UserLoginSecurity save(UserLoginSecurity loginSecurity);

    Optional<UserLoginSecurity> findByUserId(String userId);
}
