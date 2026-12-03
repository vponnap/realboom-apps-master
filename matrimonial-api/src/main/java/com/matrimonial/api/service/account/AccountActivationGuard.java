package com.matrimonial.api.service.account;

import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.exception.AccountNotActivatedException;
import com.matrimonial.api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The single check behind "pay first, then select": actions that spend the customer's entitlement (sending interests,
 * revealing contacts) are refused while the account is still PENDING_ACTIVATION. Only that status blocks here; sign-in,
 * suspension and deletion are UAM's and the token cut-off's concern.
 */
@Component
@RequiredArgsConstructor
public class AccountActivationGuard {

    private final UserRepository userRepository;

    public boolean isActivated(String userId) {
        return userRepository.findById(userId)
                .map(user -> user.getAccountStatus() != DomainEnums.AccountStatus.PENDING_ACTIVATION)
                .orElse(false);
    }

    public void requireActivated(String userId) {
        if (!isActivated(userId)) {
            throw new AccountNotActivatedException();
        }
    }
}
