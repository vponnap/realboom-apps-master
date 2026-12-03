package com.railcab.uam.identity;

import com.railcab.uam.common.UamCommonConstants;
import com.railcab.uam.common.UamException;
import com.railcab.uam.users.NewUamUserBuilder;
import com.railcab.uam.users.UamUser;
import com.railcab.uam.dto.ExternalUserInfo;
import com.railcab.uam.enums.UamEnums;
import com.railcab.uam.helper.RName;
import com.railcab.uam.users.repository.UamUserRepository;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Bridges an externally-authenticated identity (Keycloak/OIDC) onto a local {@link UamUser} --
 * finds the existing user by email, or provisions one on first login. Backend-agnostic: goes
 * through {@link UamUserRepository} only, same as every other identity flow in this service.
 */
@Component
public class ExternalIdentityResolver {

    private final UamUserRepository userRepository;

    public ExternalIdentityResolver(UamUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UamUser resolveOrCreate(ExternalUserInfo info, UamEnums.UserType defaultUserType) {
        if (!StringUtils.hasText(info.email())) {
            throw new UamException("Identity provider did not return an email claim.");
        }
        UamUser user = userRepository.findByEmailIgnoreCase(info.email())
                .orElseGet(() -> createUser(info, defaultUserType != null ? defaultUserType : UamEnums.UserType.OPS));

        if (user.getStatus() != UamEnums.UserStatus.ACTIVE) {
            throw new UamException(UamCommonConstants.USER_NOT_ACTIVE_MESSAGE);
        }
        return user;
    }

    private UamUser createUser(ExternalUserInfo info, UamEnums.UserType userType) {
        String displayName = StringUtils.hasText(info.name()) ? info.name() : info.preferredUsername();
        UamUser user = NewUamUserBuilder.newUser()
                .userName(info.email())
                .email(info.email())
                .fullName(StringUtils.hasText(displayName) ? new RName(displayName) : null)
                .roles(List.of(userType.name()))
                .build();
        return userRepository.save(user);
    }
}
