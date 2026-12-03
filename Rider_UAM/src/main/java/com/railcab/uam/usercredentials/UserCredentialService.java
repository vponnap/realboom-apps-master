package com.railcab.uam.usercredentials;

import com.railcab.uam.common.UamException;
import com.railcab.uam.passwordsHistory.PasswordHistory;
import com.railcab.uam.enums.UamEnums.AuthProvider;
import com.railcab.uam.enums.UamEnums.PasswordChangeReason;
import com.railcab.uam.helper.AuditInfo;
import com.railcab.uam.passwordsHistory.PasswordHistoryRepository;
import com.railcab.uam.security.PasswordService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class UserCredentialService implements UserCredentialServiceUseCase {
    private final UserCredentialRepository credentialRepository;
    private final PasswordHistoryRepository passwordHistoryRepository;
    private final PasswordService passwordService;

    public UserCredentialService(UserCredentialRepository credentialRepository,
                                 PasswordHistoryRepository passwordHistoryRepository,
                                 PasswordService passwordService) {
        this.credentialRepository = credentialRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.passwordService = passwordService;
    }

    public VerifyPasswordOutput verifyPassword(VerifyPasswordInput input) {
        String userId = input.userId();
        String rawPassword = input.rawPassword();
        boolean verified = credentialRepository.findByUserIdAndProvider(userId, AuthProvider.LOCAL)
                .filter(credential -> Boolean.TRUE.equals(credential.getActive()))
                .map(credential -> StringUtils.hasText(credential.getPasswordHash())
                        && passwordService.matches(rawPassword, credential.getPasswordHash()))
                .orElse(false);
        return new VerifyPasswordOutput(verified);
    }

    public SetPasswordOutput setPassword(SetPasswordInput input) {
        String userId = input.userId();
        String rawPassword = input.rawPassword();
        boolean temporary = input.temporary();
        if (!StringUtils.hasText(userId)) {
            throw new UamException("User id is required");
        }
        if (!StringUtils.hasText(rawPassword)) {
            throw new UamException("Password is required");
        }
        LocalDateTime now = LocalDateTime.now();
        UserCredential credential = credentialRepository.findByUserIdAndProvider(userId, AuthProvider.LOCAL)
                .orElseGet(() -> UserCredential.builder()
                        .userId(userId)
                        .provider(AuthProvider.LOCAL)
                        .primaryCredential(true)
                        .createdAt(now)
                        .build());
        String hash = passwordService.hash(rawPassword);
        credential.setPasswordHash(hash);
        credential.setPasswordChangedAt(now);
        credential.setForcePasswordChange(temporary);
        credential.setActive(true);
        credential.setUpdatedAt(now);
        UserCredential saved = credentialRepository.save(credential);

        passwordHistoryRepository.save(PasswordHistory.builder()
                .userId(userId)
                .credentialId(saved.getId())
                .passwordHash(hash)
                .algorithm("BCrypt")
                .changeReason(temporary ? PasswordChangeReason.ADMIN_RESET : PasswordChangeReason.USER_CHANGED)
                .audit(AuditInfo.builder().createdAt(now).updatedAt(now).build())
                .build());
        return new SetPasswordOutput(saved);
    }

    public FindActiveCredentialOutput findActiveCredential(FindActiveCredentialInput input) {
        return new FindActiveCredentialOutput(credentialRepository.findByUserIdAndProvider(input.userId(), input.provider())
                .filter(credential -> Boolean.TRUE.equals(credential.getActive())));
    }

    public ListByUserOutput listByUser(ListByUserInput input) {
        return new ListByUserOutput(credentialRepository.findByUserId(input.userId()));
    }

    public DeactivateOutput deactivate(DeactivateInput input) {
        UserCredential credential = credentialRepository.findById(input.id())
                .orElseThrow(() -> UamException.notFound("Credential not found"));
        credential.setActive(false);
        credential.setUpdatedAt(LocalDateTime.now());
        credentialRepository.save(credential);
        return new DeactivateOutput();
    }
}
